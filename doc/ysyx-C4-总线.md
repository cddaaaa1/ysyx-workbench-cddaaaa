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

```
MicroBench PASS
Scored time: 301272.401 ms
Total  time: 335872.252 ms
NPC: GOOD TRAP at pc = 0x80005694 (code = 0)
Simulation: 195115438 cycles, 195115438 instructions, IPC = 1.0000, last pc = 0x80005694
```

NPC的RTC读取最终调用的是 C++ 的 gettimeofday()，所以这里的scored time 和 total time 体现的是电脑运行仿真所消耗的时间， 而不是硬件所用的时间。待改为使用mcycle 指令周期数来计算时间

#### 综合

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

## AXI总线协议

```
araddr  ---> -+   读地址
arvalid --->  AR  主机提供的读地址有效
<--- arready -+   从机可以接收读地址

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


