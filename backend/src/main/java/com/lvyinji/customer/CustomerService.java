package com.lvyinji.customer;

import java.util.List;
import java.util.Map;

import com.lvyinji.account.service.AccountService;
import com.lvyinji.store.Input;
import com.lvyinji.store.StoreData;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CustomerService {
    public record Address(String recipientName, String recipientMobile, String fullAddress, boolean defaultAddress) {}
    public record Profile(String nickname, String mobile) {}
    public record Password(String oldPassword, String password, String confirmPassword) {}

    private final StoreData data;
    private final AccountService accounts;
    private final PasswordEncoder encoder;

    public CustomerService(StoreData data, AccountService accounts, PasswordEncoder encoder) {
        this.data = data;
        this.accounts = accounts;
        this.encoder = encoder;
    }

    public Map<String, Object> profile(long user) {
        return data.require("SELECT USERNAME,NICKNAME,MOBILE FROM SYS_USER WHERE ID=?", "账号不存在", user);
    }

    public void saveProfile(long user, Profile form) {
        data.update("UPDATE SYS_USER SET NICKNAME=?,MOBILE=? WHERE ID=?",
                Input.optional(form.nickname(), 48, "昵称"), Input.optional(form.mobile(), 24, "手机号"), user);
    }

    @Transactional
    public void changePassword(long user, Password form) {
        data.lockUser(user);
        String old = accounts.requirePassword(form.oldPassword());
        String password = accounts.requirePassword(form.password());
        if (password.codePointCount(0, password.length()) < 8 || !password.equals(form.confirmPassword())) {
            throw Input.bad("新密码至少 8 个字符，并须与确认密码一致");
        }
        String hash = (String) data.one("SELECT PASSWORD_HASH FROM SYS_USER WHERE ID=?", user).get("passwordHash");
        if (!encoder.matches(old, hash)) {
            throw Input.bad("原密码错误");
        }
        data.update("UPDATE SYS_USER SET PASSWORD_HASH=?,AUTH_VERSION=AUTH_VERSION+1 WHERE ID=?", encoder.encode(password), user);
    }

    public List<Map<String, Object>> addresses(long user) {
        return data.rows("""
                SELECT ID,RECIPIENT_NAME,RECIPIENT_MOBILE,FULL_ADDRESS,IS_DEFAULT
                FROM USER_ADDRESS WHERE USER_ID=? ORDER BY IS_DEFAULT DESC,ID
                """, user);
    }

    @Transactional
    public void saveAddress(long user, Long id, Address form) {
        data.lockUser(user);
        String name = Input.required(form.recipientName(), 64, "收货人");
        String phone = Input.required(form.recipientMobile(), 24, "收货手机号");
        String address = Input.required(form.fullAddress(), 320, "完整地址");
        if (id != null) {
            data.require("SELECT ID FROM USER_ADDRESS WHERE USER_ID=? AND ID=?", "地址不存在", user, id);
        }
        if (form.defaultAddress()) {
            data.update("UPDATE USER_ADDRESS SET IS_DEFAULT=0 WHERE USER_ID=?", user);
        }
        int defaultFlag = form.defaultAddress() ? 1 : 0;
        if (id == null) {
            data.update("""
                    INSERT INTO USER_ADDRESS (USER_ID,RECIPIENT_NAME,RECIPIENT_MOBILE,FULL_ADDRESS,IS_DEFAULT)
                    VALUES (?,?,?,?,?)
                    """, user, name, phone, address, defaultFlag);
        } else {
            data.update("""
                    UPDATE USER_ADDRESS SET RECIPIENT_NAME=?,RECIPIENT_MOBILE=?,FULL_ADDRESS=?,IS_DEFAULT=?
                    WHERE ID=? AND USER_ID=?
                    """, name, phone, address, defaultFlag, id, user);
        }
    }

    @Transactional
    public void removeAddress(long user, long id) {
        data.lockUser(user);
        data.update("DELETE FROM USER_ADDRESS WHERE USER_ID=? AND ID=?", user, id);
    }

    public List<Map<String, Object>> cart(long user) {
        return data.rows("""
                SELECT I.ID,I.QUANTITY,S.ID SKU_ID,S.SKU_NAME,S.UNIT_PRICE,S.STOCK_QTY,
                       P.ID PRODUCT_ID,P.PRODUCT_NAME,P.MAIN_IMAGE_URL,
                       CASE WHEN P.SALE_STATUS='ON_SALE' AND P.IS_DELETED=0 AND S.ENABLED=1 THEN 1 ELSE 0 END AVAILABLE
                FROM CART_ITEM I JOIN PRODUCT_SKU S ON S.ID=I.SKU_ID
                JOIN PRODUCT P ON P.ID=S.PRODUCT_ID WHERE I.USER_ID=? ORDER BY I.ID DESC
                """, user);
    }

    @Transactional
    public void addCart(long user, long sku, int quantity) {
        data.lockUser(user);
        var existing = data.one("SELECT ID,QUANTITY FROM CART_ITEM WHERE USER_ID=? AND SKU_ID=?", user, sku);
        int oldQuantity = existing == null ? 0 : (int) StoreData.number(existing, "quantity");
        if (quantity < 1 || quantity > 999 || oldQuantity + quantity > 999) {
            throw Input.bad("每个规格的购买数量须在 1 到 999 之间");
        }
        validateCartSku(sku, oldQuantity + quantity);
        if (existing == null) {
            data.update("INSERT INTO CART_ITEM (USER_ID,SKU_ID,QUANTITY) VALUES (?,?,?)", user, sku, quantity);
        } else {
            data.update("UPDATE CART_ITEM SET QUANTITY=? WHERE ID=?", oldQuantity + quantity, existing.get("id"));
        }
    }

    @Transactional
    public void changeCart(long user, long id, int quantity) {
        data.lockUser(user);
        var existing = data.require("SELECT SKU_ID FROM CART_ITEM WHERE USER_ID=? AND ID=?", "购物车商品不存在", user, id);
        validateCartSku(StoreData.number(existing, "skuId"), quantity);
        data.update("UPDATE CART_ITEM SET QUANTITY=? WHERE USER_ID=? AND ID=?", quantity, user, id);
    }

    @Transactional
    public void removeCart(long user, long id) {
        data.lockUser(user);
        data.update("DELETE FROM CART_ITEM WHERE USER_ID=? AND ID=?", user, id);
    }

    private void validateCartSku(long sku, int quantity) {
        if (quantity < 1 || quantity > 999) {
            throw Input.bad("每个规格的购买数量须在 1 到 999 之间");
        }
        var row = data.require("""
                SELECT S.STOCK_QTY FROM PRODUCT_SKU S JOIN PRODUCT P ON P.ID=S.PRODUCT_ID
                WHERE S.ID=? AND S.ENABLED=1 AND P.SALE_STATUS='ON_SALE' AND P.IS_DELETED=0
                """, "规格不存在或商品已下架", sku);
        if (StoreData.number(row, "stockQty") < quantity) {
            throw Input.conflict("库存不足");
        }
    }
}
