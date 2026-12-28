# logistics-frontend

基于区块链的物流货运管理系统 —— 前端部分，使用 **Vue 3 + Vite + Element Plus + Vue Router + Axios + Ethers.js** 构建。

## 启动

需要 Node.js `^20.19.0` 或 `>= 22.12.0`，并确保后端已启动在 `http://localhost:8080`。

```sh
npm install
npm run dev
```

访问 <http://localhost:5173>。

## 常用脚本

```sh
npm run dev       # 开发服务器（热更新）
npm run build     # 生产构建，输出到 dist/
npm run preview   # 预览生产构建
npm run lint      # oxlint + eslint 检查并修复
npm run format    # Prettier 格式化 src/
```

## 目录说明

```text
src/
├── main.js                 # 应用入口
├── App.vue                 # 根组件
├── router/index.js         # 路由与登录守卫
├── services/authService.js # Axios 实例与认证接口封装
├── assets/                 # 样式与静态资源
└── views/
    ├── auth/               # 登录、注册
    ├── admin/              # 管理后台（仪表盘、用户、订单、司机分配）
    ├── user/               # 普通用户（创建订单、我的订单）
    └── driver/             # 司机端（配送任务与历史）
```

## 接口地址

前端默认请求 `http://localhost:8080`，配置位于 `src/services/authService.js`（`API_BASE_URL`）以及各页面组件中的 `apiBaseUrl`。如修改后端端口或部署地址，请同步修改。

完整的项目介绍、合约说明与部署步骤见仓库根目录的 [README.md](../README.md)。
