# C4 总线

### 异步总线

#### 接口信号

```
+-----+ inst  ---> +-----+
| IFU | valid ---> | IDU |
+-----+ <--- ready +-----+
```

**valid**: IFU 发出，表示inst上是有效的指令
**ready**: IDU 发出，表示自己已经准备好接收


#### 通信逻辑

**IFU 状态图**
```
   +--+ valid = 0
   |  |
   |  v         valid = 1
1. idle ----------------------> 2. wait_ready <-+
   ^                                |    |      | ready = 0
   +--------------------------------+    +------+
              ready = 1
```

**idle**: 空闲，IFU 没有指令发送。 valid = 0, 保持空闲。 valid = 1, 有指令发送，IFU进入wait_ready, 并提供发送的指令
**wait_ready**: IFU等待IDU接收指令。 ready = 0, IDU 忙， 握手尚未成功，继续等待。 ready = 1, IDU接收指令， 握手成功，返回idle , valid恢复为0


## 总线视角下的处理器设计

**集中式控制**: 由一个全局控制器统一安排处理器各模块的工作 

**分布式控制**: 制让模块根据本地状态，通过接口握手来决定是否交接消息


## 系统总线

### 评估单周期NPC的主频和程序性能

#### 运行MicroBench-train

```sh
make -C am-kernels/benchmarks/microbench ARCH=riscv32e-npc mainargs=train DIFFTEST=0 ITRACE=0 run
```

```
MicroBench PASS
Scored time: 301272.401 ms
Total  time: 335872.252 ms
NPC: GOOD TRAP at pc = 0x80005694 (code = 0)
Simulation: 195115438 cycles, 195115438 instructions, IPC = 1.0000, last pc = 0x80005694
```

NPC的RTC读取最终调用的是 C++ 的 gettimeofday()，所以这里的scored time 和 total time 体现的是电脑运行仿真所消耗的时间， 而不是硬件所用的时间。待改为使用mcycle 指令周期数来计算时间

#### 综合

从工作台根目录生成 RTL，再用 ECC 综合 `NPC` 并运行静态时序分析。

```sh
make -C npc-chisel verilog
cd ~/Projects/ecc
ecc run --project npc --run-id chisel-recheck
cat npc/runs/chisel-recheck/Synthesis_yosys/report/post_synthesis/qor_summary.rpt
```

单周期版本的原始报告保存在 `npc/runs/chisel/`，其中 `clock` 的 `FREQ` 为 281 MHz。

**DPI-C 无法被综合**
最初，MEM 实例化在 IFU 和 LSU 内部，通过 DPI-C 访问仿真存储器。DPI-C 调用无法综合。ebreak 和 sim_retire 仅接收 NPC 的状态信息，可以通过 SYNTHESIS 宏屏蔽相关仿真代码。MEM 的 rdata 则向 NPC 提供指令和数据，直接清空 MEM 会使 NPC 内部依赖 rdata 的信号失去驱动。

**解决方案**: 沿用 E 阶段的做法，将 MEM 移到外层仿真模块TOP，并通过 NPC 顶层引出的存储器接口连接。综合时选择 NPC 为顶层

``` scala
class TOP extends Module {
  val npc  = Module(new NPC)
  val imem = Module(new MEM)
  val dmem = Module(new MEM)

  imem.io <> npc.io.imem
  dmem.io <> npc.io.dmem
}
```

**综合结果**

- 主频: 281MHz
- microbench需要运行 195115438 / 281M = 0.69s 

### 完整握手信号的SimpleBus

```
+-----+ reqValid           ---> +-----+
|     | <---           reqReady |     |
|     | addr[log2(N)-1:0]  ---> |     |
|     | wen                ---> |     |
| CPU | wdata[31:0]        ---> | MEM |
|     | wmask[3:0]         ---> |     |
|     | <---          respValid |     |
|     | respReady          ---> |     |
|     | <---        rdata[31:0] |     |
+-----+                         +-----+
```

### IFU  

**状态机**
```mermaid
stateDiagram-v2
    [*] --> s_req
    s_req --> s_req: reqFire = 0 
    s_req --> s_wait_resp: reqFire
    s_wait_resp --> s_wait_resp: respFire = 0 
    s_wait_resp --> s_req: respFire，更新 PC
```

```scala 
io.mem.reqValid  := state === s_req && !reset.asBool
io.mem.respReady := state === s_wait_resp && io.out.ready && !reset.asBool

io.out.valid     := state === s_wait_resp && io.mem.respValid && !reset.asBool
```

### MEM 

**状态机**

```mermaid
stateDiagram-v2
    [*] --> s_idle
    s_idle --> s_idle: reqFire = 0
    s_idle --> s_access: reqFire，锁存请求
    s_access --> s_access: wait_counter > 0，计数减 1
    s_access --> s_resp: wait_counter == 0，执行一次读写
    s_resp --> s_resp: respReady = 0，保持 respValid 和 rdata
    s_resp --> s_idle: respFire
```

```verilog 
assign reqReady  = (state == s_idle) && !rst;
assign respValid = (state == s_resp) && !rst;
```

### LSU 

**状态机**

```mermaid
stateDiagram-v2
    [*] --> s_req
    s_req --> s_req: reqFire = 0
    s_req --> s_wait_resp: load/store 请求握手成功
    s_wait_resp --> s_wait_resp: respFire = 0
    s_wait_resp --> s_req: respFire，WBU 接收结果

    note right of s_req
        非访存指令直接交给 WBU，保持 s_req
    end note
```

```scala 
// load 或 store 时，当EXU发出的指令有效，发出访存请求 
io.mem.reqValid  := state === s_req && io.in.valid && (isLoad || isStore) && !reset.asBool、

// 当下游及WBU就绪，接受响应
io.mem.respReady := state === s_wait_resp && io.out.ready && !reset.asBool

// 两种情况 1. 非访存指令WBU就绪就放行上游 2. 访存指令需要等待响应有效
io.in.ready  := io.out.ready && Mux(isLoad || isStore,
    state === s_wait_resp && io.mem.respValid,
    state === s_req
)

// 两种情况 1. 非访存指令直接交给 WBU 2. 访存指令等响应有效后再交付
io.out.valid := !reset.asBool && io.in.valid && Mux(isLoad || isStore,
   state === s_wait_resp && io.mem.respValid,
   state === s_req
)
```

### 时序

**测试程序**

```sh
make -C my-test/asm TEST=prog_sb run WAVE=1                       # 运行并生成波形
rg -A 2 '<probe>:' my-test/asm/build/prog_sb.dump                 # 查 sb 和 lw 的 PC
gtkwave my-test/asm/build/prog_sb.vcd my-test/gtkw/simplebus.gtkw # 打开 SimpleBus 信号布局
```

```
80000000 <_start>:
80000000:	00000597          	auipc	a1,0x0
80000004:	03058593          	addi	a1,a1,48 # 80000030 <sample>
80000008:	0ab00613          	addi	a2,zero,171

8000000c <probe>:
8000000c:	00c580a3          	sb	a2,1(a1)
80000010:	0005a683          	lw	a3,0(a1)
80000014:	1234b2b7          	lui	t0,0x1234b
```

![prog_sb 的 SimpleBus 取指与访存时序](../pic/C4-simplebus-prog-sb-时序.png)


### MEM   

## AXI总线协议

```
araddr  ---> -+   读地址
arvalid --->  AR  主机提供的读地址有效
<--- arready -+   从机可以接收读地址，

<--- rdata   -+   返回的读数据
<--- rresp    |   读响应状态，表示读操作是否成功
<--- rvalid   R   从机返回的读数据和读响应有效
rready  ---> -+   主机可以接收读数据和读响应

awaddr  ---> -+   写地址
awvalid --->  AW  主机提供的写地址有效
<--- awready -+   从机可以接收写地址

wdata   ---> -+   写数据
wstrb   --->  |   写字节使能，每一位对应一个字节，1 表示写入
wvalid  --->  W   主机提供的写数据和字节使能有效
<--- wready  -+   从机可以接收写数据和字节使能

<--- bresp   -+   写响应状态，表示写操作是否成功
<--- bvalid   B   从机返回的写响应有效
bready  ---> -+   主机可以接收写响应
```

### AXI 特点

1. 读写分离，可以在一个周期同时传输读和写
2. 写地址和写数据分离
3. 每个通道有完整的握手信号. 这样, 总线可以在向master传输上一个请求的回复之前, 就向slave传输发送下一个请求, 从而实现请求的并发传输和处理

**ps:当前多周期NPC无法利用好上述优势**
1. 当前NPC不会同时进行多个访存; IFU 会等下游的访存响应完成才更新PC取下一条指令
2. 写地址和写数据会同时就绪

### AXI握手信号约束

**死锁**: master和slave互相都在等待对方先将握手信号置1，结果无限等待

**活锁**: master和slave都在试探性地握手

以下两条规则出自 Arm《AMBA AXI and ACE Protocol Specification》（IHI 0022H.c）。

1. **防止死锁**　The VALID signal of the AXI interface sending information must not be dependent on the READY signal of the AXI interface receiving that information. [A3.3.1，PDF 第 44 页](https://documentation-service.arm.com/static/602a9df190ee6824a1e02b98#page=44)
2. **防止活锁**　When VALID is asserted, it must remain asserted until the handshake occurs, at a rising clock edge when VALID and READY are both asserted. [A3.2.1，PDF 第 41 页，图 A3-2](https://documentation-service.arm.com/static/602a9df190ee6824a1e02b98#page=41)

### IFU 升级成 AXI4Lite 

#### 信号名替换

取指请求（AR 通道）
reqValid  → arvalid
reqReady  → arready
addr      → araddr

取指响应（R 通道）
respValid → rvalid
respReady → rready
rdata     → rdata
error     → rresp 

#### 去掉组合路径

AXI 明确要求，主设备接口的输入与输出之间不能有组合路径。SimpleBus 设计中有rdata -> 译码 -> LSU.ready -> LSU.in.ready -> IFU.out.ready -> IFU.respReady 的组合路径。如果从设备恰好也有respReady -> rdata 的组合路径，两个模块接起来之后会形成组合环路。虽然MEM中没有这样的路径，但根据约定还是改掉这部分。 

**修改方案**

IFU的respReady需要和io.out.ready无关。对于AXI，rready需要和io.out.ready无关。 

```mermaid
stateDiagram-v2
    state "s_req<br/>拉高 arvalid，araddr = pcReg" as s_req
    state "s_wait_resp<br/>拉高 rready" as s_wait_resp
    state "s_hold_inst<br/>拉高 io.out.valid，保持指令和 PC" as s_hold_inst

    [*] --> s_req
    s_req --> s_wait_resp: arvalid && arready
    s_wait_resp --> s_hold_inst: rvalid && rready，锁存 rdata 到 instReg
    s_hold_inst --> s_req: io.out.fire，更新 PC
```


#### arvalid 复位时序

Arm 规范要求，复位期间 `ARVALID` 必须保持为 0。解除复位后，主设备最早可以在第一个采样到 `ARESETn=1`（对应 NPC 的 `reset=0`）的 `ACLK` 上升沿之后拉高 `ARVALID`。见 [《AMBA AXI and ACE Protocol Specification》IHI 0022H.c，A3.1.2 节，图 A3-1（第 40 页）](https://documentation-service.arm.com/static/602a9df190ee6824a1e02b98#page=40)。

简单点说，arvalid 应该再reset 解除后第一个时钟T1上沿后拉高。T1上升沿， MEM采样到arvalid=0,不进行握手。T2及第二个上升沿采样到arvalid=0，才首次握手。

**修改前**

```scala
// arvalid 在第一个上沿前拉高
io.imem.arvalid := state === s_req  && !reset.asBool 
```

**修改后**

```scala 
val fetchEnabled = RegInit(false.B)
fetchEnabled := true.B  // 在复位解除后第一个时钟上沿拉高

//同样在在复位解除后第一个时钟上沿拉高
io.imem.arvalid := state === s_req && fetchEnabled && !reset.asBool
```

### MEM 升级为AXI4Lite

**区分read_state和write_state**

1. 省略读写标签：如果公用，需要用标签来区分现在的访存类型
2. 结构清晰
3. 并发时，两侧可以停在不同的阶段


**读通道**

和simpleBus 一致

```mermaid
stateDiagram-v2
    [*] --> s_idle
    s_idle --> s_access: arvalid && arready，锁存请求
    s_access --> s_access: wait_counter > 0，计数减 1
    s_access --> s_resp: wait_counter == 0，执行一次读
    s_resp --> s_resp: rready=0，保持 rvalid 和 rdata
    s_resp --> s_idle: rready && rvalid 
```

**写通道**

- AW 握手表示MEM收到了写地址
- W 握手表示MEM收到了写数据和字节掩码
- AW 和 W 握手后， B 通道握手来通知LSU 写的结果

```mermaid
stateDiagram-v2
    direction TB
    state "s_idle<br/>分别接收 AW 和 W，和锁存数据或地址" as s_idle
    state "s_access<br/>等待写入" as s_access
    state "s_resp<br/>bvalid = 1，bresp = OKAY" as s_resp

    [*] --> s_idle: 复位
    s_idle --> s_idle: 尚未收齐
    s_idle --> s_access: 地址和数据已收齐
    s_access --> s_access: 计数大于零，减一
    s_access --> s_resp: 计数为零，写一次
    s_resp --> s_resp: 等待 bready
    s_resp --> s_idle: B 握手
```

「地址和数据已收齐」对应 RTL 条件

```systemverilog
(have_aw || aw_fire) && (have_w  || w_fire)
```

`have_aw` 和 `have_w` 标志是否已完成 AW 和 W 握手并已锁存数据和地址

### LSU 升级为AXI4Lite

LSU 每次处理一条指令。load 启动读状态机，store 启动写状态机。非访存指令直接交给 WBU，两侧都保持在 `s_req`。

#### 读通道（read_state）

```mermaid
stateDiagram-v2
    state "s_req<br/>有 load 时拉高 arvalid" as s_req
    state "s_wait_resp<br/>rready = io.out.ready" as s_wait_resp

    [*] --> s_req: 复位
    s_req --> s_req: AR
    s_req --> s_wait_resp: AR 握手
    s_wait_resp --> s_wait_resp: R 未握手
    s_wait_resp --> s_req: R 握手
```

R 握手当拍，WBU 接收按 load 类型选取并扩展后的读数，LSU 同时放行上游指令。

#### 写通道（write_state）

```mermaid
stateDiagram-v2
    state "s_req<br/>有 store 时分别发送 AW、W" as s_req
    state "s_wait_resp<br/>bready = io.out.ready" as s_wait_resp

    [*] --> s_req: 复位
    s_req --> s_req: AW、W 尚未全部握手
    s_req --> s_wait_resp: writeReqDone
    s_wait_resp --> s_wait_resp: B 未握手
    s_wait_resp --> s_req: B 握手
```

```scala
val writeReqDone = (awSent || awFire) && (wSent || wFire)
```

#### arvalid/awvalid/wvalid 复位时序

AXI4-Lite 对 ARVALID、AWVALID、WVALID 的要求相同： 第一个采样到 reset=0 的上升沿记为 T1，T1采样时三者都为0，T1沿后有请求的通道才可以拉高valid。参考IFU的复位时序修改，添加reqEnabled： 

```scala 
val reqEnabled = RegInit(false.B)
reqEnabled    := true.B

io.dmem.arvalid := read_state === s_req && io.in.valid && isLoad && !reset.asBool && reqEnabled
io.dmem.awvalid := writeReq && !awSent && reqEnabled
io.dmem.wvalid  := writeReq && !wSent && reqEnabled
```


### 测试AXI4-Lite 

**回归测试**

`make -C am-kernels/tests/cpu-tests/ ARCH=riscv32e-npc run` 
`make -C riscv-tests ARCH=riscv32e-npc TEST_ISA=i run`
`make -C riscv-arch-test ARCH=riscv32e-npc TEST_ISA=E run`
`make -C am-kernels/benchmarks/microbench ARCH=riscv32e-npc mainargs=test run` NPC 独立仿真通过，difftest失败，因为NEMU依旧不支持UART地址

**握手波形测试**

```sh 
make -C my-test/asm TEST=prog_sb run WAVE=1
gtkwave my-test/asm/build/prog_sb.vcd my-test/gtkw/axi4lite.gtkw
```


### AXI4-Lite 仲裁器

**当前 NPC 是否需要 AXI4-Lite 仲裁？**
1. IFU 和LSU都会发送请求，但级间的valid-ready握手会阻止他们并行请求。
2. TOP 当前实例了两个MEM(instruction memeory 和 data memory), 当前是两个master 对各自的slave 的情况

**什么时候需要仲裁器？**
1. 流水线允许取指和数据访存重叠，IFU 和 LSU 可以在同一拍发出读请求。这个改动后续B阶段再开展
2. 当前可以做的改动是将两个MEM改成一个MEM。当 IFU 和 LSU 共用一个 MEM 的 AXI4-Lite 接口时，两路读请求会竞争同一个 AR 通道，由仲裁器决定哪一路先握手。

```
+-----+      +---------+
| IFU | ---> |         |
+-----+      |         |      +------+
             | Arbiter | ---> | SRAM |
+-----+      |         |      +------+
| LSU | ---> |         |
+-----+      +---------+
```
 
**调度**

由上到下，优先级越高

```scala 
val grant = MuxCase(s_idle, Seq(
    (io.lsu.awvalid || io.lsu.wvalid) -> s_lsu_write,
    io.lsu.arvalid                    -> s_lsu_read,
    io.ifu.arvalid                    -> s_ifu_read
  ))
```

**堵塞**

仲裁器通过 io.ifu.setSlaveDefaults() 将 io.ifu.arready 默认置为 0。若 IFU 未获授权，arready 保持为 0。
此时，即使 IFU 已拉高 arvalid，本拍也不会发生读地址握手。IFU 会保持 arvalid 和 araddr，直到获准访问且 MEM 拉高 arready，
才在时钟上升沿完成握手。但当前不会出现堵塞的情况因为没有同时发生的取指和访存。

**转发**

```scala 
  switch(state) {
    is(s_ifu_read) { io.ifu :<>= io.downstream }
    is(s_lsu_read, s_lsu_write) { io.lsu :<>= io.downstream }
  }
```


### AXI4-Lite UART 

#### xbar 

```
+-----+      +---------+      +------+      +-----+
| IFU | ---> |         |      |      | ---> | UART|  [0x1000_0000, 0x1000_0fff)
+-----+      |         |      |      |      +-----+
             | Arbiter | ---> | Xbar |
+-----+      |         |      |      |      +-----+
| LSU | ---> |         |      |      | ---> | SRAM|  [0x8000_0000, 0x80ff_ffff)
+-----+      +---------+      +------+      +-----+
```

**状态机**

与仲裁器类似，在valid信号拉高时进行地址译码来判断如何接线

**错误响应** 

TODO：目前未映射的地址会卡住aribter 和 xbar的状态机，需要添加错误响应


#### uart 

照搬MEM.sv 中实现，写通路 改为： 

```scala
if (awaddr_q == 32'h1000_0000 && wstrb_q[0])
    $write("%c", wdata_q[7:0]);
```
读通路还是走 `pmem_read(araddr_q)` 因为需要调用C函数来获取时间

**arbiter和xbar的时序**

| 周期 | Arbiter 状态 | Xbar 状态 | IFU 端 (V,R) | MEM 端 (V,R) | 本拍发生的事 |
|---|---|---|---|---|---|
| T1 · 201 ns | idle | idle | (1,0) | (0,1) | IFU 发出取指请求arvalid，Arbiter 选中 IFU。 |
| T2 · 203 ns | ifu_read | idle | (1,0) | (0,1) | Arbiter 接通 IFU 和 Xbar。Xbar 看到 ARVALID=1，地址命中 MEM。 |
| T3 · 205 ns | ifu_read | mem_read | (1,1) | (1,1) | Xbar 接通 MEM。请求到达 MEM，ARREADY 传回 IFU，握手条件满足。 |
| T4 · 207 ns | ifu_read | mem_read | (0,0) | (0,0) | 在这个上升沿完成 AR 握手。MEM 锁存地址，IFU 转入等待 R 响应 |

(V,R) 表示 (ARVALID, ARREADY)

![aribter和xbar的时序](../pic/C4-arbiter和xbar时序.png)



### AXI4-Lite CLINT 

**CLINT 中断控制器**

- CLINT 中包含mtime（计时值）和 mtimecmp（计时到期值） 两个寄存器
- 当mtime >= mtimecmp, CLINT 向 CPU发出定时器中断请求

#### mtime 实现

当前 NPC 只实现 CLINT 的计时功能。`mtime` 是 64 位只读寄存器，复位时清零，之后每个时钟周期加一。在这个实现中，`mtime` 和 E 阶段的 `mcycle` 都按周期计数。软件通过内存映射地址读取 `mtime`，通过 CSR 读取 `mcycle`。

**总线与 CLINT**

CLINT 沿用 MEM、UART 的 AXI4-Lite 状态机。Xbar 将以下两个地址的访问转发给 CLINT，误写任一地址都会触发仿真中的 `$error`。

| 读地址 | CLINT 的行为 |
| --- | --- |
| `0x20000000` | 返回 `mtime[31:0]`，同时锁存该拍的 `mtime[63:32]` |
| `0x20000004` | 返回上次读低位时锁存的高 32 位 |

**软件读取**

RV32 需要两次 32 位读取才能取得完整的 `mtime`。软件约定**先读低位，再读高位**。即使低位在两次读取之间从 `0xffffffff` 回绕到 `0`，读到的高位仍与之前的低位属于同一拍。

```c
static uint64_t get_time(void) {
  uint32_t low  = *(volatile uint32_t *)RTC_ADDR;
  uint32_t high = *(volatile uint32_t *)(RTC_ADDR + 4);
  uint64_t cycles = ((uint64_t)high << 32) | low;
  return cycles * 1000000ULL / NPC_FREQ;
}
```

`NPC_FREQ` 表示每个程序秒对应的周期数，`get_time()` 据此把周期数换算成微秒。初始化时记录 `boot_time`，之后 `AM_TIMER_UPTIME` 返回 `get_time() - boot_time`。当前写法先乘后除，长时间运行时需留意 64 位中间乘积溢出。

**测试与周期上限**

```sh
make -C am-kernels/tests/am-tests ARCH=riscv32e-npc mainargs=t run
```

1. C2-输入输出 的 `pmem_read()` 直接获取主机，所以可以玩观察到测试每现实中的一秒打印一行。
2. 本轮修改后，程序中的一秒不在是现实世界的一秒，而是NPC跑一秒所对应仿真的事件。所以打印之间的真实间隔约为 `NPC_FREQ / 主机每秒仿真的周期数`。 当NPC频率为300MHZ时，预期3 亿多周期才能打印一句，仿真时间在一分钟以上。


## 其他

### 复位后的第一次取指 SimpleBus 握手为何在波形中不可见

![IFU 复位后首次取指握手不可见的波形](../pic/C4-复位后握手不可见.png)

#### 第一次解决

**分析原因**

```c
void single_cycle() {
  top->clock = 1; eval_and_dump();
  top->clock = 0; eval_and_dump();
}

void sim_reset(int cycles) {
  top->reset = 1;
  while (cycles-- > 0) single_cycle();
  top->reset = 0;
  npc_state = NPCState{};
}
```

仿真将撤销复位和拉高时钟放在了同一次eval()中处理，reset=0 后的第一次状态判断在201ns的时钟上沿；此时IFU在s_req, 所以reqValid=1,IMEM 在s_idle, 所以reqReady=1。IFU 进入 s_wait_resp，IMEM 进入 s_access。等 eval() 返回，两个状态都已更新，两个请求信号也都已变回 0。

**解决方案**

在top->reset =0 后补一次eval_and_dump()

![显示第一次握手](../pic/C4-显示第一次握手.png)

#### 第二次解决

首次取指的握手时序见 [arvalid 复位时序](#arvalid-复位时序)。


### Arbiter 中组合路径修改

**修改前**

已ifu AR 通道握手为例。 如果要保持之前的时序，arbiter 需要在arvalid拉高的同一拍就完成接线，这回导致以下的组合路径

ifu.arready = mem.arready && 本拍选中了 IFU

```scala 
val route = Mux(state === s_idle, grant, state)

  switch(route) {
    is(s_ifu_read) {
      connectAXI(io.ifu)
    }
    is(s_lsu_read, s_lsu_write) {
      connectAXI(io.lsu)
    }
  }
```

**修改后**

多等一拍来决定接线。

```scala 
  switch(state) {
    is(s_ifu_read) {
      connectAXI(io.ifu)
    }
    is(s_lsu_read, s_lsu_write) {
      connectAXI(io.lsu)
    }
  }
```

### 中断和异常

**异常**

由 CPU 在执行当前指令时检测到的内部错误或特殊事件触发，为同步事件 

- 非法指令异常
- 取值访问异常
- 缺页异常

**中断**

通常来自CPU 外部设备的异步事件

- 外部IO中断，如按下一个键
- 处理器间中断

