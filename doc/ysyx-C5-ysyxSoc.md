# C5 ysyxSoc 

## 接入 ysyxSoc 并测试mrom 

### 存储相关设备

| 存储设备 | 典型存放内容 | 主要特性 |
|---|---|---|
| MROM | 固定启动指令、只读常量 | 只读，断电不丢。CPU 可以从中取指，不能用 sw 修改内容。 |
| Flash | 程序镜像，包括指令、只读常量、已初始化变量的初始值 | 断电不丢，可擦写。支持 XIP 时，CPU 可直接从中取指。 |
| PSRAM | 运行时的栈、堆、全局变量，也可存放加载进来的指令 | 可读写，断电丢失，芯片内部处理刷新。当前 SoC 映射 4 MiB。 |
| SDRAM | 运行时的栈、堆、全局变量、指令，以及较大的数组或缓冲区 | 可读写，断电丢失，需要控制器定期刷新。当前 SoC 映射 32 MiB。 |
| SRAM | 启动阶段的小栈、临时变量、小缓冲区，也可存放短程序 | 片上、访问延迟低、无需刷新，断电丢失。当前 SoC 映射 8 KiB。 |

### 设备读取长度

- 如果能充分利用总线的带宽, 一次多读出一些数据, 就有可能减少将来真正访问内存的次数
- 读取设备寄存器可能改变其状态,如串口接收寄存器会从队列中取走一个字节
- AXI4-Lite 的读请求无法区分读 1 字节还是 4 字节，完整 AXI 可用 ARSIZE 指明每拍读取的字节数

### AXI 新增信号

- `AWID/BID/ARID/RID`: 响应ID对应请求ID
- `AWLEN/ARLEN`: 一次请求传几拍
- `AWSIZE/ARSIZE`: 每拍传多少字节。SIZE = 0、1、2 分别表示每拍 1、2、4 字节
- `AWBURST/ARBURST`: 多拍传输时地址怎么变
- `WLAST、RLAST`: 标记最后一拍数据。单拍传输的第一拍也是最后一拍。

### 改动

**NPC顶层修改**
- 为接入ysyxSoc,NPC接口设置为master, slave, interrupt 
- 仲裁器从 TOP 移入 NPC，IFU 和 LSU 共用一个对外 Master，未使用的 Slave 输出置零
- CLINT 需要留在NPC内部（待做）

**Makefile**: 按 ARCH 设置仿真顶层、RESET PC、仿真文件等

**仿真cpp**: `sim.cpp` 切换顶层文件和寄存器访问路径

**复位与MROM**: 
- MROM是一种非易失储存器，其地址空间是0x2000_0000~0x2000_0fff
- RESET_PC 从 Makefile 传到 IFU，NPC从MROM中取出第一条指令ebreak

**AM**: 新增riscv32e-ysyxsoc.mk


## 在ysyxSoC中输出第一个字符

**UART 写通路**

CPU 执行向 UART_TX 地址写字符 -> AXI4 Xbar -> AXI4-to-APB -> `uart_top_apb` 将MMIO地址转换为寄存器偏移 -> `uart_regs` 产生 `tf_push` -> `uart_transmitter` 内的 `uart_tfifo` 保存字符 -> `uart_transmitter` 逐位发送 -> `uart_tx`

仿真时，`uart_tfifo` 中的 `$write("%c", data_in)` 会在字符入队时向终端回显字符；这只是仿真输出，不代表 TX 引脚已经发送完毕。

**UART 地址**

UART 使用地址低三位作为寄存器偏移，对应 `uart_top_apb.v` 中的 `assign reg_adr = in_paddr[2:0];`。
`uart_defines.v` 中定义 `UART_REG_TR` 的偏移为零。

```c
#define UART_BASE 0x10000000L
#define UART_TX   0x0
```

**编译和链接**

```
# 编译并链接，程序自己提供 _start
riscv64-linux-gnu-gcc \
  -march=rv32e \
  -mabi=ilp32e \
  -Os -ffreestanding -fno-pie -no-pie \
  -nostdlib -static \
  -Wl,--build-id=none,-e,_start,-Ttext=0x30000000 \
  my-test/c/tests/char_test.c \
  -o ./my-test/c/build/char_test.elf
```

**提取和反汇编**
`.bin` 不包含 ELF 入口地址或段地址。
```
riscv64-linux-gnu-objcopy -O binary ./my-test/c/build/char_test.elf ./my-test/c/build/char_test.bin
riscv64-linux-gnu-objdump -d ./my-test/c/build/char_test.elf
```

**RTL**
```
# 将复位 PC 设为 Flash 基址
make -B -C npc-chisel verilog ARCH=riscv32e-ysyxsoc RESET_PC=0x30000000
```

**仿真**

程序会进入死循环，所以关闭批处理模式，通过 SDB 执行 100 条指令后退出。此测试验证 UART FIFO 入队时的仿真终端回显，不单独验证 `uart_tx` 串行帧。

```
printf 'si 100\nq\n' | make -C npc-chisel sim-run \
  ARCH=riscv32e-ysyxsoc RESET_PC=0x30000000 \
  VERILATOR='verilator +define+FAST_FLASH' \
  BATCH=0 \
  IMG="$PWD/my-test/c/build/char_test.bin"
```

## 为ysyxSoC添加AM运行时环境

**程序地址**

| 地址 | 含义 
|---|---|
| CPU 取指地址  | 复位后 CPU 从哪里开始取第一条指令（RESET_PC）        | 
| 程序链接地址  | 链接器认为程序各节在内存中的地址（linker_ysyxsoc.ld定义）|
| 镜像加载位置  | 仿真器把 .bin 文件内容放到哪个模拟存储器 (MROM, 仿真cpp定义)|

**栈和堆**

通过链接脚本 `linker_ysyxsoc.ld`
```
_sram_start = 0x0f000000; 
_stack_size = 0x1000;      // sram 大小为0x2000, 留一半给heap

_stack_top = _sram_start;
. = _stack_top + _stack_size;
```

**打印字符**：和Char_test 中一致

**无法运行的测试**

`make -C am-kernels/tests/cpu-tests ARCH=riscv32e-ysyxsoc run` 部分测试BAD TRAP 因为全局变量放在.bss接，.bss 仍使用 MROM地址。MROM不支持写，触发assert


### 重新支持DIFFTEST
  
- 更改 NEMU的内存模型： YSYXSOC 使用 4 KiB MROM + 8 KiB SRAM; NPC使用原来的16 MiB PMEM
- `init_difftest()` 中 `ref_difftest_memcpy` 将NPC的 mrom 复制到 nemu 中 


## 其他问题

### 首条指令反汇编失败

**现象**在实现测试MROM的访问这个任务时，trace.cpp:60 报 assert(count == 1)

**分析**
使用gdb查看第一条指令提交是的pc和指令
```
gdb --args npc-chisel/build/sim/sim-ysyxSoCFull -b \
  am-kernels/tests/am-tests/build/amtest-riscv32e-ysyxsoc.bin
```
进入 GDB 后执行：
```
break *sim_retire
run
printf "pc=0x%08x inst=0x%08x\n", $edi, $esi
```
断点看到首条提交是 `pc=0x80000000, inst=0x00000000`。当时程序镜像加载在 Flash（`0x30000000`），CPU 却从 `0x80000000` 取指，因此复位 PC 与程序地址不匹配。


### 去掉换行也能输出

UART 用 `$write("%c", data_in)` 打印字符。Verilator 编译选项 `--autoflush` 会及时刷新仿真输出，因此单独输出 `A` 时无需追加 `\n`。


### Soc sram 存在哪里？

**现象**
我忘记了要添加sram的C++ 数组，但意外发现dummy.c跑通了

**解释**
之前，NPC 的 PMEM 由仿真侧的 C++ 数组实现，CPU 通过 DPI-C 函数读写。 的 SRAM 由 SoC 内部的 RTL 模块实现，无需在 ++ 中额外分配存储空间。 

