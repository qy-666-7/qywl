# 基于区块链的物流货运管理系统

一个基于 **FISCO BCOS 联盟链** 的物流货运管理系统，覆盖「用户注册登录 → 创建订单 → 分配多段司机 → 取货/送达存证 → 签收/拒签」的完整物流业务流程。订单核心数据、运输状态和照片哈希全部上链，MySQL 与 Redis 负责链下索引和会话缓存。

- **前端**：Vue 3 + Vite + Element Plus + Vue Router + Axios + Ethers.js
- **后端**：Spring Boot 2.1 + FISCO BCOS Java SDK 2.9.1 + Spring Data JPA + Spring Data Redis
- **智能合约**：Solidity 0.4.25（FISCO BCOS 2.x）
- **存储**：MySQL 8（业务数据）+ Redis（会话与临时私钥缓存）+ 本地文件（货物照片）

## 功能特性

- **多角色权限体系**：物流公司（管理员 Boss）、司机（Driver）、普通用户（RegularUser）三种角色，角色与账户状态在链上校验。
- **用户管理**：注册时生成链上地址与私钥并绑定角色；登录时校验地址与私钥是否匹配，签发会话 Token；管理员可启用/停用账户。
- **订单管理**：发货人创建订单并填写发收货信息；物流公司为订单分配 1～5 名司机，对应最多 5 段运输。
- **多段运输流转**：每一段司机取货时上传货物照片哈希与重量，送达后确认；最后一段完成后由收货人签收或拒签。每段运输的司机、重量、照片哈希、时间及订单状态变更历史均可链上追溯。
- **图片存证**：货物照片上传至服务器后计算文件哈希，并将 `photoHash` 写入智能合约；可通过 `/uploads/images/{photoHash}.jpg` 访问存证图片。
- **链上时间**：通过 `MockTimeOracle` 时间预言机合约为取货/送达记录提供统一时间戳（演示用途）。
- **事件日志**：合约发出 `OrderCreated`、`OrderAssigned`、`PickedUp`、`Delivered`、`Signed`、`Rejected`、`StatusChanged` 等事件，便于链上审计。

## 系统架构

```mermaid
flowchart LR
    U[浏览器] --> FE["前端<br/>Vue 3 + Vite + Element Plus"]
    FE -->|REST / JSON| BE["后端<br/>Spring Boot 2.1"]
    BE --> DB[("MySQL 8<br/>用户索引 / 业务数据")]
    BE --> RD[("Redis<br/>会话 Token / 临时私钥")]
    BE --> FS["uploads/images<br/>货物照片"]
    BE -->|FISCO BCOS Java SDK| BC["FISCO BCOS 2.x 联盟链"]
    subgraph BC
      C1[User.sol]
      C2[LogisticsSystem.sol]
      C3[MockTimeOracle.sol]
    end
```

### 订单状态流转

订单状态定义在 `LogisticsSystem.sol` 的 `OrderStatus` 枚举中：

```text
Created（已创建）
  └─ assignDrivers ─► Assigned（已分配司机）
        ├─ 司机 1 取货 ─► InTransit1 ─ 送达 ─► Delivered1
        ├─ 司机 2 取货 ─► InTransit2 ─ 送达 ─► Delivered2
        ├─ ……（最多 5 段）
        └─ 最后一段 DeliveredN ─ confirmReceipt ─► Signed（已签收）/ Rejected（已拒签）
```

- 每一段取货由对应司机调用 `pickupCargoN(orderId, photoHash, weight)`，仅在该段司机本人且上一段已送达时可执行；
- `markDeliveredN` 由该段司机确认送达；
- 当全部司机段送达后，收货人调用 `confirmReceipt(orderId, accept)` 完成签收或拒签；
- 每次状态变化都会写入 `StatusHistory` 并触发 `StatusChanged` 事件。

## 技术栈

| 分层 | 技术 |
| --- | --- |
| 前端 | Vue 3.5、Vue Router 5、Element Plus 2、Axios、Ethers.js 6、Vite 7、ESLint / Oxlint / Prettier |
| 后端 | Java 8、Spring Boot 2.1.1、Spring Data JPA、Spring Data Redis、Lombok、Gradle 6.3 |
| 区块链 | FISCO BCOS 2.x、FISCO BCOS Java SDK 2.9.1、Web3j 4.8.7、Solidity 0.4.25、solc-gradle-plugin |
| 数据存储 | MySQL 8、Redis、本地文件系统（`uploads/images`） |

## 目录结构

```text
.
├── README.md                     # 项目说明（本文件）
├── er-diagram.md                 # 链上数据结构关系图（Mermaid ER 图）
├── .gitignore
├── .gitattributes
├── logistics-frontend/           # Vue 3 前端
│   ├── index.html
│   ├── package.json
│   ├── vite.config.js
│   ├── public/
│   └── src/
│       ├── main.js
│       ├── App.vue
│       ├── router/index.js       # 路由与登录守卫
│       ├── services/authService.js
│       ├── assets/
│       └── views/
│           ├── auth/             # 登录、注册
│           ├── admin/            # 管理后台（仪表盘、用户、订单、车辆/司机分配）
│           ├── user/             # 普通用户（创建订单、我的订单）
│           └── driver/           # 司机端（配送历史/任务处理）
└── logisticsSystem/              # Spring Boot 后端
    ├── build.gradle
    ├── settings.gradle
    ├── gradle/wrapper/           # Gradle 6.3 wrapper 配置与 jar
    └── src/main/
        ├── contracts/            # Solidity 合约源码
        │   ├── User.sol
        │   ├── LogisticsSystem.sol
        │   ├── MockTimeOracle.sol
        │   └── AggregatorInterface.sol
        ├── java/com/logistics/blockchain/logisticsSystem/
        │   ├── Application.java
        │   ├── config/           # FISCO BCOS SDK、合约、CORS、Web 配置
        │   ├── constants/        # 合约常量（ABI/BIN 路径等）
        │   ├── controller/       # /user、/logistics REST 接口
        │   ├── service/          # 合约调用封装（UserService、LogisticsSystemService 等）
        │   ├── model/            # 请求/响应 BO、实体、通用响应
        │   └── repository/       # Spring Data JPA Repository
        └── resources/
            ├── application.properties
            ├── abi/              # 合约编译产物 ABI
            ├── bin/              # 合约编译产物 BIN（ecc / sm）
            └── conf/             # FISCO BCOS SDK 证书（ca.crt / sdk.crt / sdk.key）
```

## 智能合约说明

| 合约 | 说明 |
| --- | --- |
| `User.sol` | 用户注册、登录校验、启用/停用与角色管理。角色枚举：`Boss = 0`（物流公司/管理员）、`Driver = 1`（司机）、`RegularUser = 2`（普通用户）；关键操作受 `onlyBoss` / `onlyActiveUser` 限制。 |
| `LogisticsSystem.sol` | 物流核心合约：订单创建、司机分配（1～5 段）、各段取货（照片哈希、重量、时间）、送达确认、签收/拒签、状态历史查询；关键操作受 `onlyCompany` / `onlyRegisteredDriver` 等修饰器限制。 |
| `MockTimeOracle.sol` | 模拟时间预言机，按 `AggregatorInterface` 提供当前时间戳，便于本地测试。 |
| `AggregatorInterface.sol` | Chainlink 风格预言机接口定义。 |

链上数据实体与链下用户表的关系可参考 [`er-diagram.md`](./er-diagram.md)。

## 快速开始

### 环境要求

| 组件 | 版本 / 说明 |
| --- | --- |
| JDK | 8（项目 `sourceCompatibility = 1.8`） |
| Gradle | 6.3（`gradle/wrapper` 已配置腾讯云镜像；可使用本机 Gradle 或 IntelliJ IDEA 导入） |
| Node.js | `^20.19.0` 或 `>= 22.12.0`（与 `package.json` 的 `engines` 一致） |
| MySQL | 8.x，默认库名 `wl` |
| Redis | 5+，默认 `localhost:6379` |
| FISCO BCOS | 2.x 节点（至少 1 个共识节点，默认配置为 2 个 peer 端口） |

### 1. 准备区块链网络与合约

1. 启动 FISCO BCOS 2.x 节点，将节点地址填写到 `logisticsSystem/src/main/resources/application.properties` 的 `network.peers[0]`、`network.peers[1]`（示例值为 `192.168.233.128:20200/20201`，请按实际环境修改）。
2. 准备 SDK 证书：将 `ca.crt`、`sdk.crt`、`sdk.key` 放入 `logisticsSystem/src/main/resources/conf/`（仓库内附带的是本地测试链证书，正式部署请替换为自己的证书）。
3. 编译并部署合约：合约源码位于 `src/main/contracts/`，已编译的 ABI/BIN 位于 `src/main/resources/abi/`、`src/main/resources/bin/`。可使用 [FISCO BCOS 控制台](https://fisco-bcos-documentation.readthedocs.io/) 或项目内的 `solc-gradle-plugin` 重新编译，然后依次部署 `User`、`MockTimeOracle`、`LogisticsSystem`。
4. 将部署得到的合约地址填入 `application.properties`：
   - `contract.userAddress`
   - `contract.mockTimeOracle`
   - `contract.logisticsSystemAddress`

> 合约中的 `company`（物流公司地址）在部署 `LogisticsSystem` 时确定，管理员相关操作需使用对应私钥。

### 2. 初始化 MySQL 与 Redis

```sql
CREATE DATABASE wl DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
```

`spring.jpa.hibernate.ddl-auto=update` 会在启动时自动创建/更新用户表 `wuliu`，无需手动建表。启动本地 Redis（默认 `localhost:6379`）。

### 3. 配置后端

配置文件：`logisticsSystem/src/main/resources/application.properties`

| 配置项 | 说明 | 默认值（本地测试） |
| --- | --- | --- |
| `network.peers[0/1]` | FISCO BCOS 节点地址 | `192.168.233.128:20200/20201` |
| `cryptoMaterial.certPath` | SDK 证书目录 | `conf` |
| `system.groupId` | 群组 ID | `1` |
| `system.hexPrivateKey` | 系统账户私钥，可用环境变量 `SYSTEM_HEX_PRIVATE_KEY` 覆盖 | 仓库内置测试值 |
| `contract.*Address` | 各合约地址 | 部署后填写 |
| `spring.datasource.url` | MySQL 连接串 | `jdbc:mysql://localhost:3306/wl?...` |
| `spring.datasource.username` / `password` | 数据库账号，可用 `DB_USERNAME` / `DB_PASSWORD` 覆盖 | `root` / 仓库内置测试值 |
| `spring.redis.host` / `port` | Redis 地址 | `localhost` / `6379` |
| `server.port` | 后端端口 | `8080` |
| `spring.servlet.multipart.max-file-size` | 图片上传大小限制 | `10MB` |

### 4. 启动后端

```powershell
cd logisticsSystem

# 开发模式（需本机安装 Gradle 6.3 并配置 JAVA_HOME 为 JDK 8）
gradle bootRun

# 或构建可执行 jar（输出到 dist/，资源文件会同步复制到 dist/）
gradle bootJar
cd dist
java -jar logisticsSystem-exec.jar
```

启动后后端监听 `http://localhost:8080`，上传的图片保存在运行目录下的 `uploads/images/`（不存在会自动创建）。

### 5. 启动前端

```powershell
cd logistics-frontend
npm install
npm run dev
```

浏览器访问 <http://localhost:5173>。前端默认请求 `http://localhost:8080`（见 `src/services/authService.js` 及各页面中的 `apiBaseUrl`），如修改后端端口或地址，请同步修改前端配置；后端 CORS 默认允许 `http://localhost:5173` 与 `http://127.0.0.1:5173`。

常用脚本：

```powershell
npm run build     # 生产构建，输出到 dist/
npm run preview   # 预览构建产物
npm run lint      # oxlint + eslint 检查并修复
npm run format    # Prettier 格式化 src/
```

### 6. 基本使用流程

1. 打开前端进入**注册**页，选择角色（普通用户 / 司机），填写姓名与邮箱提交；保存页面返回的**钱包地址**和**私钥**（仅自己保管，后续用于登录）。
2. 在**登录**页输入钱包地址与私钥登录，系统校验地址与私钥匹配后签发会话 Token。
3. **普通用户**：创建订单（填写发收货人信息与地址）、查看个人订单、在全部运输完成后确认签收或拒签。
4. **物流公司（管理员）**：在管理后台查看用户列表、启用/停用账户、查看所有订单并分配 1～5 段司机（`/logistics/assignDrivers`）。
5. **司机**：查看分配给自己的配送任务，取货时上传货物照片并填写重量（照片哈希与重量上链），送达后确认；下一段司机继续取货，直至最后一段送达。
6. **签收**：收货人确认收货后订单变为 `Signed`，拒签则变为 `Rejected`。

> 司机和管理员账号需在合约/后台具有对应角色；首次使用可通过管理员在用户管理页启用所需账户。

## 主要接口一览

### 用户模块（`/user`）

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| POST | `/user/register` | 注册用户（链上注册并生成地址/私钥） |
| POST | `/user/login` | 地址 + 私钥登录，签发 Redis 会话 Token |
| GET | `/user/list` | 用户列表（管理员） |
| GET | `/user/info/{userAddress}` | 查询用户信息 |
| GET | `/user/role/{userAddress}` | 查询用户角色 |
| POST | `/user/activate` / `/user/deactivate` | 启用 / 停用用户（管理员） |
| GET | `/user/session-status` | 校验当前会话 Token |
| POST | `/user/logout` | 退出登录并清理会话 |

### 物流模块（`/logistics`）

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| POST | `/logistics/createOrder` | 创建订单 |
| POST | `/logistics/assignDrivers` | 分配 1～5 段司机 |
| POST | `/logistics/pickupCargo1` ～ `pickupCargo5` | 第 N 段司机取货（上传照片哈希与重量） |
| POST | `/logistics/markDelivered1` ～ `markDelivered5` | 第 N 段司机确认送达 |
| POST | `/logistics/confirmReceipt` | 收货人签收 / 拒签 |
| POST | `/logistics/batchUpdateOrderStatus` | 批量更新订单状态（管理员） |
| POST | `/logistics/upload/image` | 上传货物照片并返回文件哈希 |
| GET | `/logistics/orderCount` | 订单总数 |
| GET | `/logistics/basicOrders`、`stringInfos`、`driverInfos`、`deliveries` | 查询订单基本信息、发收货信息、司机信息、各段交付信息 |
| GET | `/logistics/deliveryExists`、`deliveryPhotoHash`、`deliveryWeight`、`deliveryTime` | 查询某段交付是否存在及其照片哈希/重量/时间 |
| GET | `/logistics/orderStatusHistory` | 订单状态变更历史 |
| GET | `/logistics/user/{userAddress}/orders`、`/logistics/order/{orderId}` | 查询用户订单 / 订单详情 |
| GET | `/logistics/company`、`timeOracle`、`userContract` | 查询合约关联地址 |

## 数据模型

- **链下用户表 `wuliu`**：`id`、`address`（唯一）、`name`、`email`、`role`、`is_active`、`public_key`、`created_at`、`updated_at`，由 JPA 自动维护。
- **Redis 会话数据**（有效期 1 小时）：`user_session:{address}` → 登录 Token；`user_private_key:{address}` → 临时缓存的用户私钥。
- **链上结构**：`BasicOrder`（订单主信息）、`StringInfo`（发收货详细信息）、`DriverInfo`（1～5 段司机地址）、`DeliveryData`（各段照片哈希、重量、时间）、`StatusHistory`（状态变更记录）。
- 完整关系见 [`er-diagram.md`](./er-diagram.md)。

## 安全说明

- 本项目用于课程设计 / 毕业设计等学习演示场景，**请勿直接用于生产环境或存放真实敏感数据**。
- 仓库中的 `application.properties` 默认值、`src/main/resources/conf/sdk.key` 等仅对应本地测试链环境；生产部署请替换为自己的证书与合约，并通过环境变量 `SYSTEM_HEX_PRIVATE_KEY`、`DB_USERNAME`、`DB_PASSWORD` 覆盖默认凭据。
- 演示登录流程会在浏览器 `localStorage` 中保存用户私钥，后端也会将私钥临时缓存到 Redis（1 小时），实际生产应改为钱包签名等更安全的认证方案。
- 图片上传目录 `uploads/`、构建产物、依赖目录、论文资料等已通过 `.gitignore` 排除，不纳入版本库。

## 参考资料

- [FISCO BCOS 官方文档](https://fisco-bcos-documentation.readthedocs.io/)
- [FISCO BCOS Java SDK](https://github.com/FISCO-BCOS/java-sdk)
- [Vue 3 文档](https://vuejs.org/) · [Vite 文档](https://vite.dev/) · [Element Plus](https://element-plus.org/)
- [Spring Boot 文档](https://spring.io/projects/spring-boot)
