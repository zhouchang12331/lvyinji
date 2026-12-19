package com.lvyinji.account.mapper;

import java.util.List;

import com.lvyinji.account.model.Account;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface AccountMapper {
    @Select("""
            SELECT U.USERNAME, U.PASSWORD_HASH, U.ENABLED, R.ROLE_CODE, U.AUTH_VERSION
            FROM SYS_USER U
            JOIN SYS_ROLE R ON R.ID = U.ROLE_ID
            WHERE U.USERNAME = #{username}
            """)
    Account findByUsername(@Param("username") String username);

    @Insert("""
            INSERT INTO SYS_USER (USERNAME, PASSWORD_HASH, ROLE_ID)
            SELECT #{username}, #{passwordHash}, ID
            FROM SYS_ROLE
            WHERE ROLE_CODE = 'CUSTOMER'
            """)
    int insertCustomer(@Param("username") String username, @Param("passwordHash") String passwordHash);

    @Select("""
            SELECT P.PERMISSION_CODE
            FROM SYS_PERMISSION P
            JOIN SYS_ROLE_PERMISSION RP ON RP.PERMISSION_ID = P.ID
            JOIN SYS_ROLE R ON R.ID = RP.ROLE_ID
            WHERE R.ROLE_CODE = #{roleCode}
            ORDER BY P.PERMISSION_CODE
            """)
    List<String> findRolePermissions(@Param("roleCode") String roleCode);
}
