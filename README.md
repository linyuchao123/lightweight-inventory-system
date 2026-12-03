# 轻量进销存管理系统

面向中小型商户的轻量级进销存管理系统，覆盖采购、销售、库存与经营数据查询。
《专业综合实习（软件工程）》实训项目，前后端分离。

## 技术栈

| 层 | 技术 |
| --- | --- |
| 前端 | Vue 3 + TypeScript + Vite + vue-router + Element Plus |
| 后端 | JDK 17 + Spring Boot 3 + Spring MVC + MyBatis |
| 数据库 | MySQL 8 |
| 鉴权 | JWT + BCrypt |

## 目录

- `server/` 后端（端口 8080，接口前缀 `/api`）
- `web/` 前端（端口 5173，Vite 将 `/api` 代理到后端）
- `docs/需求说明.md` 原始需求说明
- `.scratch/lightweight-inventory-system/` 规格说明书与 15 张开发工单
- `GLOSSARY.md` 统一术语表

## 本地启动

前置：JDK 17、Node 22、MySQL 8 已安装并启动。

1. 建库与账号（在 MySQL 中执行）：

   ```sql
   CREATE DATABASE IF NOT EXISTS lightweight_inventory DEFAULT CHARSET utf8mb4;
   CREATE USER IF NOT EXISTS 'inventory'@'localhost' IDENTIFIED BY '';
   GRANT ALL ON lightweight_inventory.* TO 'inventory'@'localhost';
   ```

   连接参数见 `server/src/main/resources/application.yml`；表结构由 `schema.sql` 在启动时自动创建。

2. 启动后端。PATH 中没有全局 `mvn`，使用仓库内的 wrapper，并显式指定 JDK 17：

   ```bash
   cd server
   JAVA_HOME=$(/usr/libexec/java_home -v 17) ./mvnw spring-boot:run
   ```

   > Windows / Linux 请把 `JAVA_HOME` 换成对应的 JDK 17 路径。

3. 启动前端：

   ```bash
   cd web
   npm install
   npm run dev
   ```

4. 浏览器访问 `http://localhost:5173`。

## 演示账号

| 角色 | 用户名 | 默认口令 |
| --- | --- | --- |
| 管理员 | `admin` | `admin123` |
| 操作员 | `operator` | `operator123` |

口令取自 `app.bootstrap.*`，可用环境变量 `INVENTORY_ADMIN_PASSWORD` /
`INVENTORY_OPERATOR_PASSWORD` 覆盖。账号仅在 `sys_user` 为空时预置，重启不会覆盖已改过的口令。

## 演示数据

启动时幂等预置：主仓库 `MAIN`、供应商 `XX 商贸`、客户 `散客`，以及三个商品，
其中 `DEMO-P01`「某品牌饮料」参考单价 30.00、安全库存 15、期初库存余额 20 箱。

期初库存余额是系统启用前的初始状态，不是一次库存变动，因此没有对应的库存流水。
可按 `docs/需求说明.md` 第八章的完整使用故事从 20 箱起步走通：
采购 50 箱草稿 → 审核后 70 箱 → 80 箱销售出库单被拒 → 改 60 箱审核后 10 箱
→ 触发库存预警 → 经营看板核对四项数字。

## 测试与构建

```bash
# 后端：黑盒 HTTP API 测试（需 MySQL 已启动）
cd server && JAVA_HOME=$(/usr/libexec/java_home -v 17) ./mvnw test

# 前端：类型检查 + 生产构建
cd web && npm run build
```

全项目唯一测试接缝为后端对外 HTTP API 黑盒；测试使用独立前缀的隔离 fixture，
不会删除演示数据与人工 UAT 产生的数据。

## 金额口径

- **今日入库金额 / 今日出库金额**：按**审核时间**归属当日、仅统计**已审核**单据的明细金额之和；草稿不计入。
- **库存总金额**：Σ（各商品当前库存余额 × 参考单价），实时值。
- **预警商品数量**：库存余额低于安全库存的商品数，与库存预警列表使用同一查询口径。

> 需求说明第八章原文写的是「月底 / 本月」，本实现按规格说明书 Q2 收敛为「今日」口径，人工验收请按此核对。
