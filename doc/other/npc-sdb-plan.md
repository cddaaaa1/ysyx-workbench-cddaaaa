# NPC SDB 实现与后续计划

更新日期：2026-11-06

当前状态：参考实现已同步到仓库 `npc/`。已支持 `si`、`si N`、`c`、批处理和 EOF 退出；未实现单步指令打印、`q`、寄存器查看和 NEMU DiffTest。

## 当前代码树

```text
npc/
├── csrc/
│   ├── include/
│   │   ├── utils.h                  [已完成：统一状态]
│   │   │   ├── NPCState：state / retired / retire_pc / halt_pc / halt_ret
│   │   │   ├── 默认 state=NPC_STOP，halt_ret=1
│   │   │   └── extern NPCState npc_state
│   │   ├── npc.h                    [已完成：执行接口]
│   │   │   ├── single_cycle() / sim_finished()
│   │   │   └── npc_exec(n) / npc_statistics()
│   │   └── pmem.h                   [保留：内存接口]
│   │
│   ├── npc.cpp                      [已完成：执行控制]
│   │   ├── 定义唯一 npc_state
│   │   ├── total_cycles / total_instructions：跨单步累计
│   │   ├── exec_once()
│   │   │   ├── 检查仿真器结束和累计周期上限
│   │   │   ├── 清除 retired → single_cycle() → 周期加一
│   │   │   ├── END 时在完整周期结束后记录 halt_pc
│   │   │   └── 发生提交才返回 true
│   │   ├── execute(n)：每次实际提交后，指令计数加一、n 减一
│   │   ├── npc_exec(n)：检查状态 → RUNNING → 执行 → STOP/END/ABORT
│   │   └── npc_statistics()：输出周期、指令数、IPC、最近提交 PC
│   │
│   ├── dpi.cpp                      [已完成：RTL 回传]
│   │   ├── sim_retire(pc, inst)：保存 retire_pc，设置 retired
│   │   └── ebreak(code)：保存 halt_ret，设置 END
│   │
│   ├── main.cpp                     [已完成：生命周期与时钟]
│   │   ├── 解析 -b / --batch 和镜像路径
│   │   ├── 缺少镜像参数时失败；minirv-npc 检查 pmem_load 返回值
│   │   ├── 加载镜像 → 创建模型 → 复位 100 周期
│   │   ├── 设置批处理模式 → sdb_mainloop()
│   │   ├── single_cycle() 驱动 RTL，eval_and_dump() 求值与推进时间
│   │   ├── 持有 top / contextp / tfp，保留波形和 NVBoard 分支
│   │   └── SDB 返回后：统计 → 清理 → 返回结果
│   │
│   ├── monitor/sdb/
│   │   ├── sdb.h                    [已完成：入口声明]
│   │   │   └── sdb_set_batch_mode() / sdb_mainloop()
│   │   └── sdb.cpp                  [已完成：最小命令层]
│   │       ├── readline 提示符 (npc)，保存历史并释放输入
│   │       ├── 命令表：si / c，使用范围 for 遍历，无需 NR_CMD
│   │       ├── si 默认一条；检查正整数、溢出和尾部非法字符
│   │       ├── c 调用 npc_exec(UINT64_MAX)
│   │       ├── 批处理直接执行 c，随后返回
│   │       └── 交互 EOF 返回；未注册 q
│   │
│   └── pmem.cpp                     [保留：现有内存与设备实现]
│
└── Makefile                         [已完成：构建接入]
    ├── 收集 csrc/*.cpp、monitor/sdb/*.cpp 及对应头文件
    ├── 添加 csrc 头文件搜索路径，链接 readline
    ├── NPC_ARGS 默认 -b，sim-run 使用批处理
    └── NPC_ARGS= 可进入交互模式
```

## 已确定的执行约定

- `npc_state` 在 `npc.cpp` 定义，类型在 `utils.h`，不再混用 `sim`、`sim_state`。
- 寄存器和 PC 仍由 RTL 保存，NPCState 只记录仿真控制和提交信息。
- 一次 `single_cycle()` 不等于一条指令，只按实际提交消耗步数。
- 同拍提交与 ebreak 都会被处理：先完成周期，保存结束 PC，再累计提交数。
- `halt_pc` 在完整周期结束后取 `retire_pc`，不依赖两个 DPI 回调的先后顺序；前提是当前 RTL 每拍最多提交一条指令。
- 默认周期上限为 200000000，按累计运行周期计算，不包含初始化复位周期；单步之间不重置。
- `MAXCYCLE=N` 可覆盖上限。改变编译参数后需要确保重新构建，例如使用新的 BUILD_DIR；当前 Makefile 不自动跟踪参数变化。
- 内层等待提交时也检查周期上限和仿真器结束，异常退出设为 ABORT。
- 暂停不复位、不重载镜像、不销毁模型。
- 交互 EOF：STOP 时返回成功；END 按 halt_ret 判断；ABORT 返回失败。
- 批处理：仅 END 且 halt_ret=0 时返回成功。
- END / ABORT 后再输入 si 或 c，只提示重启，不继续执行。
- 当前没有主动的非法指令检测接口；不能把 ABORT 理解为已覆盖所有 RTL 错误。

## 运行命令

在仓库根目录执行：

```sh
# Build.
make -C npc sim ARCH=minirv-npc

# Batch: run the default dummy image.
make -C npc sim-run ARCH=minirv-npc

# Interactive: si, si N, c; Ctrl-D exits.
make -C npc sim-run ARCH=minirv-npc NPC_ARGS=

# CPU tests: ensure AM_HOME and NPC_HOME point to this repository.
make -C am-kernels/tests/cpu-tests run ARCH=minirv-npc
```

默认 dummy 镜像需要存在；也可通过 `IMG=/path/to/image.bin` 指定其他镜像。

```text
cpu-tests run ARCH=minirv-npc
└── 构建各测试的 AM 镜像
    └── abstract-machine/scripts/platform/npc.mk
        └── make -C $(NPC_HOME) sim-run ARCH=$(ARCH) IMG=$(IMAGE).bin
            └── sim-npc_top -b <image>
                └── main → sdb_mainloop → cmd_c → npc_exec
                    └── execute → exec_once → single_cycle → RTL / DPI
                        └── 结束结果 → 进程退出码 → PASS / FAIL
```

## 实施清单

- [x] 统一状态定义、声明与 DPI 写入。
- [x] 补齐执行接口，清理未接入的 NEMU 日志和单步打印依赖。
- [x] 按提交实现单步，处理停止和累计周期上限。
- [x] 接入 si / c / 批处理 / EOF。
- [x] main 改为初始化 → SDB → 统计与清理。
- [x] Makefile 接入子目录源码、readline 和批处理参数。
- [x] 从 `/tmp/npc_new/` 同步 8 个实现文件到仓库。

## 验证记录

以下为已执行的验证；本次文档更新只核对源码，未重新运行测试。

| 项目 | 仓库同步后验证 | 临时副本验证 |
| --- | --- | --- |
| Verilator / minirv-npc 构建 | 通过 | 通过 |
| dummy 批处理 | GOOD TRAP，退出码 0 | CPU 全量测试中通过 |
| 连续两次 si | 累计两条提交 | 通过 |
| 包含 load 的 si 4 | 未重复运行 | 29 周期、四条提交 |
| si 后 c，结束后再 si | 未重复运行 | 六条提交后结束，再 si 被拒绝 |
| 非法 si 参数 | 未重复运行 | 不执行指令 |
| 缺少镜像参数、文件不存在 | 未重复运行 | 退出码非零 |
| wrong 程序 | BAD TRAP，退出码 1 | 同样通过反例检查 |
| 无提交时的周期上限 | 未重复运行 | 时钟替身测试：3 周期后 ABORT、0 条提交 |
| 完整 cpu-tests | 同步后未重复全量运行 | 36 项：35 PASS，wrong 预期失败 |
| git diff --check | 同步时通过 | — |

临时副本与仓库同步时的 8 个实现文件已逐字节核对一致。
周期上限验证使用 C++ 时钟替身，未以卡死 RTL 做端到端测试，也未单独验证该场景的主程序退出码。

日志位置（临时文件可能被清理）：

- 仓库：`/tmp/npc-sync-build.log`、`/tmp/npc-sync-dummy.log`、`/tmp/npc-sync-si.log`、`/tmp/npc-sync-wrong.log`。
- 临时副本：`/tmp/npc_new/validation/*.log`，完整结果见 `cpu-tests.log`。

`wrong.c` 故意返回 1，应出现 BAD TRAP。CPU 测试现有汇总管道不能可靠反映所有失败，需查看逐项结果；未修改该规则。

## 待办与验证范围

- [ ] 按需在仓库中重新执行完整 cpu-tests，并记录结果。
- [ ] 如要使用 SoC / NVBoard / 网表路径，分别验证；本轮只验证 Verilator / minirv-npc。
- [ ] Icarus 使用独立 VPI 入口，尚未接入这套 C++ SDB。
- [ ] 后续增加单步指令打印、q。
- [ ] 后续增加寄存器读取、info r、x、表达式、监视点。
- [ ] 后续接入 NEMU DiffTest。

## 修改记录

| 日期 | 内容 | 验证 |
| --- | --- | --- |
| 2026-11-06 | 在 /tmp/npc_new 完成参考实现 | 构建、交互、反例、隔离 CPU 全量测试 |
| 2026-11-06 | 同步 8 个实现文件至仓库 npc | 构建、dummy、两次 si、wrong、差异检查 |
| 2026-11-06 | 计划移至 doc/tmp，加入忽略规则 | git check-ignore 确认生效 |
| 2026-11-06 | 按仓库源码更新本计划 | 核对文件职责、已实现行为与历史验证范围 |

后续记录：

| 日期 | 文件或功能 | 修改内容 | 验证结果 | 待处理问题 |
| --- | --- | --- | --- | --- |
| | | | | |

下一步小任务：执行交互模式的 si、si 3、c，观察退出统计，并对照 npc.cpp 找到周期计数与指令计数的不同更新位置。
