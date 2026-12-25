# C5 ysyxSoc 

## 接入 ysyxSoc 并测试mrom 

### 地址映射

| 地址范围 | 设备 | 大小 | 读写属性 | 用途 |
|----------|------|------|----------|------|
| `0x02000000–0x0200FFFF` | CLINT | 64 KB | R/W | 定时器/中断控制 |
| `0x0F000000–0x0F001FFF` | SRAM | 8 KB | R/W | 第二级BL + 栈空间 |
| `0x10000000–0x10000FFF` | UART16550 | 4 KB | R/W | 串口通信 |
| `0x10001000–0x10001FFF` | SPI master | 4 KB | R/W | Flash 控制器 |
| `0x10011000–0x10011FFF` | PS2 键盘 | 4 KB | R | 键盘输入 |
| `0x20000000–0x20000FFF` | MROM | 4 KB | R | 第一级 Bootloader |
| `0x21000000–0x211FFFFF` | VGA 帧缓冲 | 2 MB | W | 显示输出 |
| `0x30000000–0x3FFFFFFF` | Flash | 16 MB | R | 第一级 Bootloader，程序加载 |
| `0x80000000–0x803FFFFF` | PSRAM | 4 MB | R/W | 堆空间 |
| `0xA0000000–0xA3FFFFFF` | SDRAM | 64 MB | R/W | 主内存 (程序运行) |

| 存储单元 | 特性 |
|---|---|
| MROM  | 掉电保存，出厂后不可修改 |
| Flash | 掉电保存，可擦写，写入慢 |
| SRAM  | 读写快，容量小，成本高   |
| PSRAM | 容量较大，自动刷新，接口简单 |
| SDRAM | 容量大，带宽高，控制复杂 |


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

CPU 执行向 UART_TX 地址写字符 -> AXI4 Xbar -> AXI4-to-APB -> `uart_top_apb` 将MMIO地址转换为寄存器偏移 -> `uart_regs` 产生 `tf_push` -> `uart_transmitter` 内的 `uart_tfifo` 保存字符,并向终端显示字符 -> `uart_transmitter` 逐位发送 -> `uart_tx`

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
riscv-none-elf-gcc -march=rv32e -mabi=ilp32e -Os -nostdlib \
my-test/c/tests/char_test.c -o my-test/c/build/char_test.elf
```

**提取和反汇编**

```
riscv-none-elf-objcopy -O binary ./my-test/c/build/char_test.elf ./my-test/c/build/char_test.bin
riscv-none-elf-objdump -d ./my-test/c/build/char_test.elf
```

**仿真**

```
make -C npc-chisel sim-run ARCH=riscv32e-ysyxsoc BATCH=1 IMG="$PWD/my-test/c/build/char_test.bin"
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

高地址
0x0f002000  +--------------------+  _sram_end = _stack_top = _stack_pointer
            |     Stack 4 KiB    |  
            |          v         |
0x0f001000  +--------------------+  _stack_bottom = _heap_end
            |          ^         |
            |     Heap  4 KiB    |  
0x0f000000  +--------------------+  _sram_start = _heap_start
低地址


**打印字符**：和Char_test 中一致

**暂时无法运行的测试**

`make -C am-kernels/tests/cpu-tests ARCH=riscv32e-ysyxsoc run` 部分测试BAD TRAP 因为全局变量放仍使用 MROM地址。MROM不支持写，触发assert



### 重新支持DIFFTEST
  
- 更改 NEMU的内存模型： YSYXSOC 使用 4 KiB MROM + 8 KiB SRAM; NPC使用原来的16 MiB PMEM
- `init_difftest()` 中 `ref_difftest_memcpy` 将NPC的 mrom 复制到 nemu 中 



## NPC抛出Access Fault异常 *待做*


| NPC 正在做什么 | 在哪次握手检查响应 | 错误时的异常 |
|---|---|---|
| IFU 取指 | rvalid && rready 时看 rresp | Instruction access fault，mcause=1 |
| LSU 执行 lw 等读操作 | rvalid && rready 时看 rresp | Load access fault，mcause=5 |
| LSU 执行 sw 等写操作 | bvalid && bready 时看 bresp | Store access fault，mcause=7 |
*待做*
*ps*: 
- 当前mcall 和 mret的处理路径为，WBU控制写回mepc,mcause, EXU决定重定向信号
- 当LSU会发出异常时，以上路径就不够用了
- 同时，实现以上功能还需要考虑soc如何发起 Access Fault
  


## mem-test测试内存访问

测试位于am-kernels/kernels/mem-test/mem-test.c 

```c
addr = SRAM_BASE;
  do {
    *(volatile uint8_t *)addr = (uint8_t)addr;
    addr += 1;
  } while (addr < SRAM_BASE + 0x10u);
```

一个一个字节（8位）的写，写进去的时地址的低8位



## 支持全局变量的写入操作-bootloader 


**为什么需要将 .data 从 MROM 复制到 SRAM**

1. MROM 只读，不能用来保存程序运行时需要修改的全局变量。
2. 只把 .data 的运行地址放到 SRAM 还不够。 仿真启动时，程序镜像被加载到 MROM；此时 SRAM 中还没有这些全局变量的编译时初值。
3. 为 .data 分别指定加载地址和运行地址。 将加载地址（LMA）设在 MROM，用于保存初值；将运行地址（VMA）设在 SRAM，供程序运行时读写。
4. 启动时由 bootloader 初始化 .data。 在调用程序入口前，把初值从 MROM 的 LMA 复制到 SRAM 的 VMA。之后程序通过 VMA 访问全局变量


### 节对应的数据类型

| 节 | 数据类型 | VMA（运行地址） | LMA（加载地址） |
|---|---|---|---|
| .text | 指令 | MROM | MROM |
| .rodata | 只读数据，如字符串常量 | MROM | MROM |
| .data | 有初始值、可写的全局变量和 static 变量 | SRAM | MROM |
| .bss | 零初始化或未显式初始化、可写的全局变量和 static 变量 | SRAM | 通常无需实际加载数据，启动时在 SRAM 清零 |

**.sdata节**

.sdata用于存放小数据，带初值的全局变量和static 变量，例如`wanshu.c`中`ans[] = {6，28}` 8字节的数组。链接脚本中需要将他放进.data输出节，使其初值在启动时从 MROM 的 LMA 复制到 SRAM 的 VMA，供程序运行期间读写。

### bootloader

  | 节      | 起始地址   | 结束地址（不含） | 加载地址   | 大小（B） |
  | ------- | ---------- | ---------------- | ---------- | --------- |
  | `.data` | 0x0f000000 | 0x0f000020       | 0x30001184 | 32        |
  | `.bss`  | 0x0f000020 | 0x0f000034       | 无需加载   | 20        |


```c
static void boot_load(void) {
  size_t data_size = (uintptr_t)&_data_end - (uintptr_t)&_data_start;
  size_t bss_size  = (uintptr_t)&_bss_end  - (uintptr_t)&_bss_start;

  memcpy(&_data_start, &_data_load, data_size);
  memset(&_bss_start, 0, bss_size);
}
```


## 通过串口输出


### 运行hello 

- `make -C am-kernels/kernels/hello ARCH=riscv32e-ysyxsoc run` 串口只输出16个字符`"Hello, AbstractM"` 

- 原因: 16 个字符是发送 FIFO 的深度。当前没有初始化UART，transmitter 拿不到 enable 节拍来出队FIFO, 写满 16 个字符后就不再接受新字符



### UART16550初始化和传输


**UART16550 寄存器**  

`THR`: Transmit holding register, 没有单独保存字符的寄存器变量，写入的数据会被送进发送 FIFO

`DLL`: 除数寄存器低8位

`DLM`: 除数寄存器高8位

`LCR`:
Register  Bit7                 Bit6        Bit5       Bit4      Bit3      Bit2      Bit1 and Bit0
LCR       分频锁存器访问位      发送中断位   固定校验位  偶校验     校验使能  停止位      字符长度

`LSR`:
Register  Bit7       Bit6           Bit5          Bit4       Bit3   Bit2   Bit1   Bit0
LSR       错误标志  发送器空闲      发送FIFO空    Break中断     帧错误 校验错 溢出错  接收数据就绪

参考：[UART 16550 寄存器介绍](https://blog.csdn.net/qq_45226456/article/details/142097210)


**波特率配置（除数配置）**

- baud rate 波特率: 每秒传输多少个符号  11520 bit/s
- UART 16550 每16个节拍传输一个符号
- 除数 D 控制一个计数器多久产生一次 UART 节拍 enable, 频率为 fclk / D 
- 每个符号需要经过16个enbale节拍，所以波特率 ≈ fclk / (16 × D)



## 可重编的非易失存储器-Flash


### SPI总线协议


**为什么使用SPI总线**

- 串行信号
- 减少引脚数量，减少信号见干扰


**信号**

SCK:  串行时钟信号，由主设备产生
SS：  从设备片选信号, 拉低选择
MOSI：主设备输出/从设备输入引脚
MISO：主设备输入/从设备输出引脚


**SPI Master 设备寄存器**

基址为 `0x1000_1000`。下列偏移按字节计算。

```text
偏移                    寄存器       用途
0x00、0x04、0x08、0x0C  TX0～TX3     写入待发数据，每个寄存器 32 位
                        RX0～RX3     读相同地址得到接收数据，RX0 为最低 32 位
0x10                    CTRL         配置传输并启动，可轮询 GO 判断是否完成
0x14                    DIVIDER      设置 SCK 频率，f_sck = f_clk / [2 × (DIVIDER + 1)]
0x18                    SS           选择从机，bit n 写 1 选中第 n 个，如 0x80 选择 bitrev
```


**通信模式**

CPOL: 时钟空闲状态电平， 主机侧用TX_REG保存
CPHA: 在哪个边沿发送/采样数据, 
如Mode 0: CPOL=0, SCK空闲是为低; CPHA=1，主从机一致，在上沿发送数据，在下升沿读取数据。


**CTRL**

从主机视角
```text
位      字段       功能
13      ASS        1 自动片选，仅传输期间拉低 SS；0 由软件写 SS 控制片选
12      IE         1 使能传输完成中断；0 禁用
11      LSB        1 低位先传；0 高位先传
10      TX_NEG     mosi更新的边沿，1 SCK下降沿，0 SCK上升沿
9       RX_NEG     miso采样的边沿，1 SCK下降沿，0 SCK上升沿
8       GO         写 1 启动，传输完成后硬件清零
7       保留       写 0
6:0     CHAR_LEN   一次传输的位数 
```



### 基于SPI协议的位翻转模块
    

#### bitrev SPI 从机

实现位于 [`ysyxSoC/perip/bitrev/bitrev.v`](../ysyxSoC/perip/bitrev/bitrev.v)。

**为什么使用miso_reg**

设置的约定是在上沿传输，从机在第八拍下沿就收完了8bit, 但要等到第九拍上沿再传输



#### AM 设置 SPI Master

测试位于 [`bitrev-test.c`](../am-kernels/kernels/bitrev-test/bitrev-test.c)




#### bitrev 的 16 拍传输时序**

```text
SCK          +-+ +-+ +-+ +-+ +-+ +-+ +-+ +-+ +-+ +-+ +-+ +-+ +-+ +-+ +-+ +-+
             | | | | | | | | | | | | | | | | | | | | | | | | | | | | | | | |
         ----+ +-+ +-+ +-+ +-+ +-+ +-+ +-+ +-+ +-+ +-+ +-+ +-+ +-+ +-+ +-+ +-----
SS       ----+                                                               +----
             +---------------------------------------------------------------+
MOSI         |b7 |b6 |b5 |b4 |b3 |b2 |b1 |b0 |-----------------------------------
MISO     ------------------------------------|b0 |b1 |b2 |b3 |b4 |b5 |b6 |b7 |----
```

![BitRev 的 16 拍 SPI 仿真波形](../pic/C5_SPI_bitrev_时序.png)

TX_NEG=0, RX_NEG=1

| SCK 边沿 | 主机 | BitRev 从机 |
|---|---|---|
| ↑ 上升沿 | 把下一位放到 MOSI | 把返回的位放到 MISO |
| ↓ 下降沿 | 采样 MISO | 采样 MOSI |


### 直接访问 Flash


```text
+-------------+ cmd  + addr +-----------+ flash_read() +---------+
| spi_top_apb |------------>| flash_cmd |------------->| flash[] |
|             |<------------|           |<-------------|         |
+-------------+    rdata    +-----------+     data     +---------+
```



### 通过 SPI 总线访问 Flash


```text
+-------------+ TX, CTRL +---------+ MOSI: 0x03 + addr +-------------------+ flash_read() +---------+
| spi_top_apb |--------->| spi_top |------------------>| flash / flash_cmd |------------->| flash[] |
|             |<---------|         |<------------------|                   |<-------------|         |
+-------------+    RX    +---------+     MISO: data    +-------------------+     data     +---------+
```


**如何确定访问Flash的TX_NEG和RX_NEG**

```v
always @(posedge sck or posedge reset) begin
  if (reset)               cmd <= 8'd0;
  else if (state == cmd_t) cmd <= {cmd[6:0], mosi};
end
```
从机flash在上升沿读mosi, 说明主机在下降沿需要准备好， 所以TX_NEG = 1


| SCK 边沿 | 主机 | Flash 从机 |
|---|---|---|
| ↑ 上升沿 | 采样 MISO | 采样MOSI |
| ↓ 下降沿 | 把下一位放到 MOSI | miso 组合逻辑上沿前就更新下一位 |


**SPI Flash 读数据时，为什么要先做字节交换bswap？**

测试为flash装入的初始值为：`flash_test_data[] = { 0x78, 0x56, 0x34, 0x12,};`

SPI 03h 读命令规定了两个顺序: 字节按地址递增发送，每个字节内部从 bit 7 发到 bit 0, 及LSB=0 
所以先发送的是低地址的`0x78`, `SPI_RX0` 中的值为`0x78563412`, AM侧的`flash_read()` 需要再做一次字节交换


### 从flash中加载程序


**得到char_test镜像**

这是使用默认的链接脚本，段起点是 0x10000，加上这份 ELF 的头部大小 0x94，得到 .text 和 _start 的地址 0x10094。
```
riscv-none-elf-gcc -march=rv32e -mabi=ilp32e -Os -nostdlib \
my-test/c/tests/char_test.c -o my-test/c/build/char_test.elf

riscv-none-elf-objcopy -O binary ./my-test/c/build/char_test.elf ./my-test/c/build/char_test.bin
riscv-none-elf-objdump -d ./my-test/c/build/char_test.elf
```


**将镜像从flash拷贝到sram并执行**

由于没有按照sram 的地址链接，所以运行时地址是可能会出错的， 如全局变量

但char_test不会出现这样的问题： 
1. 程序最后的 j 跳回自身，是根据当前PC偏移0计算
2. sb写UART用的是绝对地址 0x10000000

```cpp
int main(const char *args) {
  uint32_t offset = 0;
  while(offset < 24){ // 镜像的大小为24字节
    *(volatile uint32_t *)(SRAM_BASE + offset) = flash_read(offset); 
    offset += 4; 
  }
  asm volatile("jr %0" :: "r"(SRAM_BASE));
  return 1; // should not reach here 
}
```


### APB 协议

![APB 协议状态机（IDLE、SETUP、ACCESS）](../pic/C5_APB_状态机.png)

| APB信号   | 功能         |
|-----------|--------------|
| `paddr`   | 访问地址     |
| `psel`    | 选中从设备   |
| `penable` | 进入访问阶段 |
| `pprot`   | 访问保护属性 |
| `pwrite`  | 1 写，0 读   |
| `pwdata`  | 写数据       |
| `pstrb`   | 写字节掩码   |
| `pready`  | 从设备就绪   |
| `prdata`  | 读数据       |
| `pslverr` | 访问出错     |



### AXITOAPB 


握手完成条件为 `psel && penable && pready`。

**[AXI4ToAPB 状态机](../ysyxSoC/src/amba/AXI4ToAPB.scala#L49)**

![SPI_RX 读时序 · APB 协议阶段与 AXI4ToAPB 状态对照](../pic/C5_AXI4ToAPB_读时序.png)



### 通过XIP访问flash

**地址映射**

| 地址空间                  | 谁访问 SPI Master 寄存器           |
| ------------------------- | ---------------------------------- |
| `0x10001000 ~ 0x10001fff` | CPU 通过 APB 直接读写寄存器        |
| `0x30000000 ~ 0x3fffffff` | XIP 状态机通过 `flash_xip_in` 访问 |

**状态机**

**[APBSPI 内部的 XIP 状态机](../ysyxSoC/src/device/SPI.scala#L65)**

**XIP 读 Flash 时序**

CPU 从 `0x30000000` 读取 `char_test.bin` 的第一条指令


![XIP 状态机时序，上半图写 SPI 寄存器，下半图轮询 CTRL 并读取 RX0](../pic/C5_XIP_SPI_状态机时序.png)



### 通过中断等待SPI master传输完成 

**之前**

``` scala
is(s_wait) {
  state := Mux(fire && !mspi.io.in.prdata(go), s_rx, s_wait) // 通过轮询GO 
}
```

**修改后**

``` scala

flash_xip_in.psel    := state =/= s_idle && state =/= s_wait //  在s_wait 等待期间停止访问 SPI Master（mspi）

is(s_wait) {
  state := Mux(mspi.io.spi_irq_out, s_rx, s_wait)  // 等待中断信号 
}
```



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



### APB 的反压

**反压**: 后面的模块未能及时处理上级模块的输入数据时，通过一个Ready信号告诉自己前面的模块暂停数据传输

在 ACCESS 阶段：
- PREADY = 0：从设备施加反压，主设备保持 PSEL、PENABLE、地址及控制信号不变。
- PREADY = 1：握手完成，主设备必须接收响应。


### String 


**问题**

`writing section '.bss' at huge (ie negative) file offset`

`objcopy` 尝试将 `.bss` 写入 BIN 镜像时，读到的 LMA 小于镜像(flash)起始地址，算出的文件偏移量为负数


**分析**

cpu-tests/string.c  中 声明了这个全局变量`char str[20];`

同一 LOAD 段内，VMA 和 LMA 的对齐规则不一致，破坏了段内的地址映射关系。ALIGN(4) 使两者恢复一致。

```text
       SRAM (VMA)                 Flash (LMA)

0x0f000000 +----------+   0x30000394 +----------+
           | .data    |              | .data    |
           | 30 Bytes |              | 30 Bytes |
0x0f00001e +----------+   0x300003b2 +----------+
           | Padding  |              | .bss     |
0x0f000020 +----------+              |          |
           | .bss     |              |          |
           +----------+              +----------+
```

**解决**

链接脚本中显式声明 .bss 的对齐要求

```
.bss : ALIGN(4) 
```

### TODO

- [DiffTest架构切换] 优化 DiffTest 构建流程，让 NPC 与 ysyxSoC 根据 ARCH 自动选择并复用匹配地址映射的 NEMU 参考库，无需手动切换 CONFIG_YSYXSOC 或重新编译。
