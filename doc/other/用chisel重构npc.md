# 用 Chisel 分阶段重构 NPC

## 目标

- **最终目标**是用 Chisel 实现完整 RV32E，并与 `npc/` 的 RTL 对齐仿真接口和执行结果。
- **基础重构-首个里程碑**是实现单周期、无访存延迟的 `minirv-npc`，用 AM `cpu-test` 和 DiffTest 验证基本执行链路。
- 从 MiniRV 阶段就按 RV32E 的需求设计级间接口和译码结构，后续逐步补齐指令和控制逻辑。

## 计划单

1. 建立基线：整理 minirv-npc 的指令范围、验收测试。
2. 打通工具链：用Chisel描述CPU顶层接口，然后转换成 Verilog
3. 实现基础执行：完成取指、译码、运算、写回和顺序执行，用小程序验证。
4. 实现控制流：加入分支和跳转，验证目标 PC 与链接地址。
5. 实现访存：接通读写接口，验证 load/store 和字节掩码。
6. 接入 NPC：连接现有仿真环境，运行最小镜像。
7. 通过软件测试：运行 minirv-npc 测试和 difftest，修复差异。
8. 分批补齐 RV32E 的算术与逻辑、控制流和访存指令，验证寄存器限制，运行 RV32E 测试和 DiffTest。


## 模块握手

```
在IDU.scala 中：
io.out.valid :=io.in.valid， valid从IFU传向EXU,IDU 在同一拍完成译码，因此直接拉io.out.valid
io.in.ready := io.out.ready，ready从EXU传回IFU,只有 EXU 能接收译码结果时，IDU 才能接收 IFU 的这条指令
```

## 基础重构-首个里程碑

- minirvnpc 
- 单周期,无访存延迟
  
### 仿真流程搭建

1. 定义 Makefile 入口。 路径统一用 $(NPC_HOME)，默认且仅支持 ARCH=minirv-npc。提供 verilog、sim 和 sim-run，其中 sim-run 接收 AM 传入的 ARCH 和 IMG。
2. 接通自动生成。 make verilog 生成 SystemVerilog 和 filelist.f。让 sim 依赖生成产物，修改 .scala、BlackBox .sv 或 build.mill 后，跑仿真时自动重新生成并编译。
3. 搭建 Verilator 仿真。 读取 filelist.f，以 NPC 为顶层。沿用镜像加载、pmem_read/write、sim_retire 和 ebreak 的逻辑，适配 C++ 读取 Chisel 的 PC 和 16 个 GPR。
4. 验证基础运行后切换 AM。 先直接用 sim-run 跑 dummy 和 wrong，确认 GOOD TRAP 和 BAD TRAP。再在 Bash 中把 NPC_HOME 指向 npc-chisel 的绝对路径，沿用 AM 的 make ARCH=minirv-npc run。AM 已经通过 $(NPC_HOME) 调用 sim-run。AM 运行入口 (abstract-machine/scripts/platform/npc.mk:28)
5. 完成回归验收。 从 AM 跑 cpu-tests，再启用 DiffTest，核对每次提交后的 PC 和 GPR。最后改一次 Chisel 源码，直接跑仿真，确认自动使用重新生成的 RTL。

**跑仿真时chisel自动重编verilog**

- `make verilog` 依赖filelist.f
- filelist.f 依赖 Chisel源码，build.mill, chiselmk, 以及filelist列出的文件是否缺失 
- sim-run 通过仿真程序 sim-NPC 间接依赖 filelist.f

## 完整单周期RV32E


| 任务 | 修改范围 |
|---|---|
| 补 17 条算术和逻辑指令 | 在 DECODER.scala 增加 SUB，以及寄存器和立即数形式的逻辑、移位、比较指令。复用已有 ALU，移位译码检查 funct7。 |
| 补 8 条 PC 相关指令 | 修改 DECODER.scala 和 EXU.scala。AUIPC 计算 PC + imm，JAL 和六条条件分支用 PC + imm 算目标地址。分支复用 ALU 比较结果，JAL 复用 WBU 的 PC + 4 写回。 |
| 补 4 条访存指令 | 修改 DECODER.scala 和 LSU.scala，实现 LB、LH、LHU、SH，对齐原 RTL 的字节和半字选择、符号扩展和写掩码。 |
| 接通原生 RV32E 仿真 | 修改 npc-chisel/Makefile，增加 ARCH=riscv32e-npc。沿用 AM 的 NPC_HOME 入口，默认仍为 minirv-npc。 |


## 待实现部分

- CSR 只读路径
- FENCE 和 FENCE.I
- CSR 写入与 Zicsr 指令
- ECALL、MRET 和同步异常
- 按需扩展中断

## 验收

- `make -C am-kernels/tests/cpu-tests ARCH=riscv32e-npc run` 除开 wrong  ALL pass, Difftest pass
- `make -C riscv-tests ARCH=riscv32e-npc TEST_ISA=i run` ALL PASS，Difftest pass
- `make -C riscv-arch-test ARCH=riscv32e-npc TEST_ISA=E run` ALL PASS, Difftest pass 
- `make -C am-kernels/benchmarks/microbench ARCH=riscv32e-npc mainargs=test run` MicroBench PASS, Difftest failed, Nemu 不支持串口访问

帮我思考，查找，除开以上测试还有什么值得进行的测试，已验证当前chisel 实现已经对齐verilog对于rv32e的实现