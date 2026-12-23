# 绿茵集 v1.0

[![Build](https://github.com/zhouchang12331/lvyinji/actions/workflows/build.yml/badge.svg)](https://github.com/zhouchang12331/lvyinji/actions/workflows/build.yml)

绿茵集是一个足球周边商城课程设计。顾客端提供商品筛选、多规格购物、地址和订单服务，管理端处理商品、库存、订单、账号权限与销售分析。支付和退款为演示操作。

## 在 IDEA 启动

1. 打开 `backend/pom.xml` 作为 Maven 项目。后端编译目标为 Java 17，本机验证使用 JDK 24。
2. 在 DM8 中准备空的项目模式。用项目账号依次执行 `database/01_schema.sql` 到 `05_demo_catalog.sql`。DIsql 中先运行 `SET CHAR_CODE UTF8`，再通过 `START` 执行各文件。项目账号需要登录以及建表、索引、过程、触发器的权限。
3. 运行 `com.lvyinji.LvyinjiApplication`。可在 IDEA 的 Run Configuration 填写环境变量，也可复制 `backend/lvyinji-local.example.yml` 为 `backend/lvyinji-local.yml` 后填写。

| 变量 | 用途 |
| --- | --- |
| `DM_URL` | JDBC 地址，默认 `jdbc:dm://127.0.0.1:5236` |
| `DM_USERNAME` | 初始化脚本所在模式的账号 |
| `DM_PASSWORD` | 项目数据库账号密码 |
| `LVYIN_ADMIN_USERNAME` | 首次初始化的超级管理员用户名，默认 `admin` |
| `LVYIN_ADMIN_PASSWORD` | 首次启动前设置强密码。系统仅在没有超级管理员时创建账号 |

4. 另开终端进入 `frontend`，使用 Node.js 22.12+ 或 24 和 pnpm 启动前端。

```powershell
pnpm install --frozen-lockfile
pnpm dev
```

默认打开 `http://127.0.0.1:5173/`。管理入口为 `/admin`。Vite 将同源 `/api` 请求转发到本地 8080，可通过 `LVYIN_API_TARGET` 更改目标。

### 高德地图选址

在[高德开放平台](https://lbs.amap.com/api/javascript-api-v2/prerequisites)申请 Web 端（JS API）Key 和安全密钥。在 `frontend/.env.local` 设置 `VITE_AMAP_KEY`，本地开发额外设置 `LVYIN_AMAP_SECURITY_CODE` 并重启 Vite。Key 用于加载地图，请按使用环境配置域名白名单。安全密钥由代理添加，避免将它放入 `VITE_` 变量或提交到 Git。

Windows 部署时，将 `deploy/windows/amap.conf.example` 复制为同目录的 `amap.local.conf`，替换安全密钥占位值，再按下文的 `-Build` 命令重新部署。已有部署需先运行 `stop.ps1`。

顾客在「个人中心 → 我的地址」新增或编辑地址时可搜索地点，也可点击地图选址。确认后将地址填入现有字段，用户可补充楼栋、门牌号后保存。地图选址会向高德发送搜索关键词或选中的坐标。收货人、手机号和手动补充的详情留在商城表单中。未配置地图或服务不可用时仍可手填地址。

打开地图时默认显示全国视图。只有点击「定位到我」才通过浏览器获取设备位置。定位失败或权限被拒绝时，仍可搜索城市、小区或手动点选。

## Windows 本机部署

部署后从 `http://127.0.0.1:8088/` 打开商城。Nginx 直接提供生产构建的静态文件，并将同源 API 请求转发给监听在 `127.0.0.1:18088` 的 Spring Boot。两个端口均绑定本机。

在项目根目录执行以下命令，使用本机已安装的 Nginx，并保持达梦数据库服务运行：

```powershell
$nginx = 'C:/tools/nginx/nginx.exe'
./deploy/windows/deploy.ps1 -NginxPath $nginx -Build
```

首次构建前，可在 `frontend` 执行 `pnpm.cmd install`。脚本使用 `frontend/dist` 和 Maven 生成的 `backend/target/lvyinji-backend-0.1.0-SNAPSHOT-exec.jar`，日志在 `deploy/windows/runtime/logs`。已有构建产物时，可省略 `-Build`。当前部署进程通过脚本启动，系统重启后可再次运行脚本。

重新部署前，可运行 `./deploy/windows/stop.ps1 -NginxPath $nginx` 停止这套部署。

### Redis 缓存

后端默认连接 `127.0.0.1:6379`，可用 `redis-cli ping` 检查连接。可在 IDEA 运行配置或本机配置文件中设置 `REDIS_HOST`、`REDIS_PORT` 和 `REDIS_PASSWORD`。设置 `LVYIN_CACHE_ENABLED=false` 可关闭目录缓存。

默认由 Spring Cache 的 `@Cacheable`、`@CacheEvict` 和 `RedisCacheManager` 管理查询缓存。设置 `LVYIN_CACHE_IMPLEMENTATION=legacy` 并重启后端可切回原版手写 Redis 目录缓存。两种实现使用独立的 Redis 键前缀。`LVYIN_CACHE_ENABLED=false` 同时关闭目录及登录资料缓存。

查询缓存覆盖默认商城首页、商品详情中的展示信息、分类和全部球队列表。登录成功及调用 `/api/auth/me` 时按角色复用页面展示用的权限列表。密码校验、会话检查、实际接口授权、规格价格和库存仍读取达梦。数据库变更提交后清除相应缓存，Redis 不可用时查询回源达梦。

## DM8 超时作业

在已初始化作业系统的 DM8 单机实例中，由 SYSDBA 执行 `database/06_timeout_job.sql`。空实例可先执行 `CALL SP_INIT_JOB_SYS(1);`。脚本中的默认项目模式为 `LVYIN_API`，使用其他账号时把作业步骤中的模式名改成相应值。作业每分钟扫描一次，支付截止时间为订单创建后 30 分钟。

## 验收

- 顾客注册后添加地址，浏览俱乐部和国家队商品，选购规格并提交订单。可以模拟支付、确认收货或申请取消。
- 管理员可查询订单、发货、审核取消并模拟退款。库存调整和订单联动都可查看库存流水。
- 超级管理员可创建管理员，管理账号启停和角色权限。
- 控制台可按日期范围查看销售趋势、销量排行、分类销售额、滞销商品和顾客消费次数。
- 公开版演示商品使用无品牌占位图。可在后台为商品配置已获授权的主图和详情图。如已有对应的本地素材，可按 `database/07_catalog_images.sql` 的路径放置并执行该脚本。

项目中有一套可重跑的验收脚本，适用于有演示目录的测试库。脚本会新增验收账号和订单。

```powershell
$env:LVYIN_REVIEW_ADMIN_PASSWORD = '填入测试库超级管理员密码'
pwsh -File ./scripts/review-api.ps1 -BaseUrl http://127.0.0.1:8080 -Administrator admin
```

后端打包使用 `mvn package`，前端生产构建使用 `pnpm build`。部署时让前端和后端通过同一站点提供服务，反向代理将 `/api` 转发到 Java 应用。

## 贡献与许可

参见 [迭代约定](CONTRIBUTING.md) 和 [更新记录](CHANGELOG.md)。项目代码采用 [MIT 许可证](LICENSE)。第三方商标和依赖由各自的权利人及许可证管理。
