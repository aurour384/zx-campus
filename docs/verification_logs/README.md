# D2 升级与启动验证日志

这些日志对应 [验证记录_D2_旧库升级与启动](../验证记录_D2_旧库升级与启动.md)。

- `d2-upgrade9-old.log`：`dfb4058` 旧后端（9 条迁移）在 `zx_campus_upgrade9` 首次启动。
- `d2-upgrade9-current.log`：当前 `main` 默认配置升级旧库失败（Flyway validations）。
- `d2-upgrade9-current-ooo.log`：当前 `main` 开启 `SPRING_FLYWAY_OUT_OF_ORDER=true` 后升级成功。
- `d2-empty-first.log`：空库 `zx_campus_emptycheck` 首次启动（17 条迁移）。
- `d2-empty-restart.log`：同库二次启动（Flyway up to date）。

说明：日志末尾的 `BUILD FAILURE` 是验证完成后手动终止 `spring-boot:run` 产生的，不是启动失败。每个启动成功的证据是日志中的 `Started ZxCampusApplication` 行。
