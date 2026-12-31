# D2 升级与启动验证日志

这些日志对应 [验证记录_D2_旧库升级与启动](../验证记录_D2_旧库升级与启动.md)。

- `d2-upgrade9-old.log`：`dfb4058` 旧后端（9 条迁移）在 `zx_campus_upgrade9` 首次启动。
- `d2-upgrade9-current.log`：当前 `main` 默认配置升级旧库失败（Flyway validations）。
- `d2-upgrade9-current-ooo.log`：当前 `main` 开启 `SPRING_FLYWAY_OUT_OF_ORDER=true` 后升级成功。
- `d2-empty-first.log`：空库 `zx_campus_emptycheck` 首次启动（17 条迁移）。
- `d2-empty-restart.log`：同库二次启动（Flyway up to date）。

说明：日志末尾的 `BUILD FAILURE` 是验证完成后手动终止 `spring-boot:run` 产生的，不是启动失败。每个启动成功的证据是日志中的 `Started ZxCampusApplication` 行。

## D4 丙侧归档

对应 [验证记录_丙_D4收尾_20261225](../验证记录_丙_D4收尾_20261225.md)：

- `d4-c07-realjob-main.log`：丙07 真实岗位 + 真实通义千问在 `main` `e552f69` 复跑 `simulated=false` 的输出（临时开关仅该进程开启）。
- `setup_course_draft_shared.py`：共用库建 `COURSE_OUTLINE_DRAFT@v1` 技能与 `COURSE_DRAFT` 编排的准备脚本（待共用环境可达后执行，不含凭证）。

## 12/31 丙侧验收执行日志（验收台账 C16/C51/C52/C53/C54）

对应 [知行课堂_验收执行与缺陷台账](../acceptance/知行课堂_验收执行与缺陷台账.md)：2026-12-31 在本机空库 `zx_campus_accept_1231`（30 条迁移，`docs/samples/demo_seed_20261228.sql` 导入样例业务数据）、dev 后端 8080、显式 `ZX_DASHSCOPE_ENABLED=false`/`ZX_LFASR_ENABLED=false`（模拟模式）上执行，代码为 main `d4b7cd5` + PR #96 构建。

- `c16_c51_c52_c53_accept_1231.log`：C16/C51/C52/C53 定向检查 46/46（脚本 `D:\xcclaude\tools\accept_1231_bing_cases.py`）。
- `d6_async_accept_1231.log`：`d6_bing_check.py` 28/28（失败恢复、重复回传、超时回收）。
- `d3_skill_workflow_accept_1231.log`：`d3_bing_check.py` 技能/编排段 23/23。
- `insight_linkage_accept_1231.log`：`insight_linkage_verify.py` 34/34（丙02 证据引用与改进待办、丙07 学习/求职辅助、丙06 录屏评价模拟链路）。
- 结论口径：五条均为「仅模拟」——AI 输出为样例模拟（`simulated=true`、文本含「模拟」），授权、状态机、版本追溯等逻辑为真实执行。
