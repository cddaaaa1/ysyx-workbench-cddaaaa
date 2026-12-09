# NPC RV32E 指令实现清单

更新日期：2026-11-16

依据当前工作区源码核对；“已实现”表示已有译码和执行路径，本次未运行指令测试。
主表列出 37 条基础运算、访存与控制流指令，另列 FENCE、ECALL、EBREAK；扩展指令单独记录。

## NPC 已实现（8 条）

| 类别 | 指令 | 源码入口 |
| --- | --- | --- |
| U 型 | LUI | `npc/vsrc/idu.v`、`alu.v` |
| 立即数运算 | ADDI | `npc/vsrc/idu.v`、`alu.v` |
| 寄存器运算 | ADD | `npc/vsrc/idu.v`、`alu.v` |
| 跳转 | JALR | `npc/vsrc/idu.v`、`exu.v`、`wbu.v` |
| 加载 | LW、LBU | `npc/vsrc/idu.v`、`lsu.v`、`wbu.v` |
| 存储 | SW、SB | `npc/vsrc/idu.v`、`lsu.v` |

## NPC 未实现（29 条）

| 类别 | 指令 | 主要待补路径 | 进度 |
| --- | --- | --- | --- | 
| U 型 | AUIPC | 当前 PC 参与运算、写回 | 完成
| 跳转 | JAL | J 型立即数、跳转目标、返回地址写回 | 
| 条件分支 | BEQ、BNE、BLT、BGE、BLTU、BGEU | B 型立即数、比较、PC 选择 |
| 加载 | LB、LH、LHU | 字节/半字提取、符号扩展或零扩展 |
| 存储 | SH | 半字写数据、掩码、访问宽度 |
| 立即数比较 | SLTI、SLTIU | 有符号/无符号比较 |
| 立即数逻辑 | XORI、ORI、ANDI | 逻辑运算 |
| 立即数移位 | SLLI、SRLI、SRAI | 移位运算、移位量、译码约束 |
| 寄存器运算 | SUB、SLL、SLT、SLTU、XOR、SRL、SRA、OR、AND | 对应译码、ALU 运算、操作数选择 |

## 系统与同步指令

| 指令 | NPC | NEMU |
| --- | --- | --- |
| EBREAK | 已接入仿真结束，使用 a0 判断结果；未实现架构异常处理 | 已接入 NEMUTRAP，使用 a0 判断结果 |
| ECALL | 未实现 | 未实现 |
| FENCE | 无专门译码和执行路径，暂列待处理 | 未实现，落入 inv |

NPC 合计：8 条基础指令已有执行路径，EBREAK 可结束仿真，其余 31 条待补或待处理。

注意：IDU 对未识别指令使用默认控制值，可能直接顺序推进 PC；这不算已支持。
`define.vh` 中定义了 opcode 或 funct3，也不代表对应指令已经实现。

## 扩展与寄存器状态

- NPC 的 CSRRS 仅有读取路径，支持读取 mvendorid、marchid、mcycle、mcycleh；没有按 rs1 置位写 CSR 的路径，不算完整 CSRRS。CSRRS 属于 Zicsr，单独记录。
- NPC 的 CSRRW、CSRRC、CSRRWI、CSRRSI、CSRRCI、FENCE.I、M 扩展指令均未实现，不计入上述清单。
- NPC 当前 GPR 使用 5 位地址、32 个寄存器，尚未收缩为 RV32E 的 16 个寄存器。

## NEMU 对照

源码：`nemu/src/isa/riscv32/inst.c`。

- 上述 37 条基础运算、访存与控制流指令均有实现，包括 LUI、AUIPC。
- EBREAK 已作为仿真退出指令实现；ECALL、FENCE 尚无实现。
- 另已实现 M 扩展：MUL、MULH、MULHSU、MULHU、DIV、DIVU、REM、REMU。
- 未实现 Zicsr 的六条 CSR 指令及 FENCE.I。
- 此处只核对指令路径，未验证完整 RV32E 架构符合性。

## 下一步小任务

先对照 NEMU 的 AUIPC，列出 NPC 实现它需要的立即数、ALU 两个操作数及写回来源，再检查当前 EXU 缺少哪个输入。



### branch 实现
branch: 
目标地址：独立加法器
分支条件：主ALU
控制信号：idu: is_branch_o , exu: branch_taken

jump: 
目标地址：独立加法器 
控制信号：is_jump_o, 

redirect_target 


