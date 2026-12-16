# 异常处理和简易操作系统

## 异常响应机制 （PA 3.1）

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

### riscv 32 异常响应

**相关csr寄存器**

csr 寄存器及控制状态寄存器

- mepc寄存器    - 存放触发异常的PC
- mstatus寄存器 - 存放处理器的状态
- mcause寄存器  - 存放触发异常的原因
- mtvec寄存器   - 存放异常入口地址
  
**自陷指令-ecall**

触发异常，进入异常响应流程

**异常响应**

1. 将当前PC值保存到mepc寄存器
2. 在mcause寄存器中设置异常号
3. 从mtvec寄存器中取出异常入口地址
4. 跳转到异常入口地址

**异常返回**

根据mepc寄存器恢复pc

#### 异常响应流程

**分工**

- `NEMU`: 模拟CPU，实现指令和异常陷入的硬件行为
- `abstract-machine`: 提供异常处理机制
- `am-kernal`: 决定异常响应行为

**程序启动，注册回调**

_start                              start.S
└── _trm_init()                     trm.c
    └── main("i")                   am-tests/src/main.c
        └── CASE('i', hello_intr, IOE, CTE(simple_trap))
            ├── ioe_init()
            ├── cte_init(simple_trap)
            │   ├── mtvec ← __am_asm_trap    设置 CPU 的异常入口
            │   └── user_handler ← simple_trap    保存 C 回调函数
            └── hello_intr()                 开始执行测试

**一次 yield() 的预期流程**

hello_intr()                                     intr.c
├── 打印提示，读取输入设备配置，调用 iset(1)
└── while (1)
    ├── 忙等一段时间
    └── yield()                                  cte.c
        ├── li a5, -1                            AM 用 -1 标记 yield
        └── ecall
            └── [CPU 硬件] 进入 M 模式异常处理
                ├── mepc ← ecall 自身的地址
                ├── mcause ← 11，更新 mstatus 
                └── PC ← mtvec 指向的入口
                    └── __am_asm_trap             trap.S
                        ├── 在栈上保存寄存器，形成Context
                        ├── __am_irq_handle(ctx)  cte.c
                        │   ├── 根据 mcause 和保存的 a5 识别 EVENT_YIELD
                        │   ├── 为这次 ecall 准备返回地址：ecall 地址 + 4
                        │   └── user_handler(ev, ctx)
                        │       └── simple_trap(ev, ctx)    intr.c
                        │           ├── case EVENT_YIELD → putch('y')    /tests/intr.c 
                        │           └── return ctx
                        ├── 从栈上恢复寄存器和 mepc
                        └── mret → 从 ecall 的下一条指令继续
                                   → yield() 返回，进入下一轮循环


#### AM 异常处理机制

**Context 上下文**

`Context *c` 是保存寄存器值的栈帧，__am_irq_handle 通过栈上的值来获得 gpr, mcause, mstatus, mepc

```cpp 
struct Context {
  // TODO: fix the order of these members to match trap.S
  uintptr_t gpr[NR_REGS], mcause, mstatus, mepc; 
  void *pdir;
};
```


**Event**

Event（事件） 是 AM 对这次陷入的分类。

```cpp
typedef struct {
  enum {
    EVENT_NULL = 0,
    EVENT_YIELD, EVENT_SYSCALL, EVENT_PAGEFAULT, EVENT_ERROR,
    EVENT_IRQ_TIMER, EVENT_IRQ_IODEV,
  } event;
  uintptr_t cause, ref;
  const char *msg;
} Event;
```

| Context 成员 | trap.S |
|---|---|
| gpr[n] | MAP(REGS,PUSH) 展开成 sw xn (n*4)sp  |
| mcause | OFFSET_CAUSE =  16 * 4        |
| mstatus| OFFSET_STATUS = 17 * 4        |
| mepc   | OFFSET_EPC = 18 * 4           |


**AM的中断处理函数**

trap.S 保存context后，用 call 直接调用

```cpp 
Context* __am_irq_handle(Context *c) {
  print_context(c);
  if (user_handler) {
    Event ev = {0};
    switch (c->mcause) {
      // AM 通过栈上的mcause 来判断异常类型，注册处理事件
      // 识别到异常号，打包成编号为EVENT_YIELD的自陷事件
      // 保存上下文阶段保存在栈上的mepc为ecall的PC，这里mepc+4,使得将来返回到自陷指令的下一条指令
      case 0x0b: ev.event = EVENT_YIELD; c->mepc += 0x4; break;  
      default: ev.event = EVENT_ERROR; break;
    }
    c = user_handler(ev, c); // 调用客户程序定义的回调函数，eg: simple_trap
    assert(c != NULL);
  }
  return c;
}
```

#### NEMU-硬件模拟 

**csrw**

- `cte_init()` 用内联汇编设置异常入口：`asm volatile("csrw mtvec, %0" : : "r"(__am_asm_trap));`

- `"r"(__am_asm_trap)` 要求用通用寄存器传入异常入口地址，`%0` 代表这个输入。本次编译选用 `a4`，先用 `auipc` 和 `addi` 算出地址，再执行 `csrw mtvec, a4`。
- 伪指令展开: `csrw mtvec, a4` ->  `csrrw x0, mtvec, a4`。因为 `rd = x0`，不会读取旧值，直接把 `a4` 中的入口地址写入 `mtvec`。
- nemu中模拟: `t = CSR; CSR = R(rs1); R(rd) = t`

**csrs**

- 伪指令展开: `csrr	t0,mcause` -> `csrrs t0, mcause, x0`。 因为`rs1 = x0`, CSR不会更新，只由rd读取CSR旧值
- nemu模拟: `t = CSR(s), CSR(s) = t | src1, R(rd) = t `


**ecall**

```cpp
// nemu/isa/riscv32/inst.c
INSTPAT("0000000 00000 00000 000 00000 11100 11", ecall  , I, s->dnpc = isa_raise_intr(0x0b, s->pc););

// nemu/isa/riscv32/system/intr.c
word_t isa_raise_intr(word_t NO, vaddr_t epc) {  // raise interrupt, 及触发一次中断或者异常
  cpu.mepc   = epc;  // 保存中断时的pc, 当前仅实现ecall, 及ecall的pc 
  cpu.mcause = NO;   // 保存陷入原因编码, ecall为0x0b
  
  return cpu.mtvec;  // 返回异常处理入口的__am_asm_trap的pc
}
```

#### 测试

`make -C am-kernels/tests/am-tests/ ARCH=riscv32e-nemu mainargs=i run`

**打印context**: 在__am_irq_handle()中通过printf输出上下文c的内容

**通过sdb观察触发自陷时的寄存器状态**


### etrace 异常处理追踪

## 简易操作系统

### yield-os 

main()
├─ cte_init(schedule)          把 schedule 注册为 AM 的事件处理函数
├─ kcontext(..., f, (void*)1L)  用 pcb[0] 的栈准备初始上下文，指针存入 pcb[0].cp
├─ kcontext(..., f, (void*)2L)  用 pcb[1] 的栈准备初始上下文，指针存入 pcb[1].cp
└─ yield()                     ecall 
   └─ __am_asm_trap            AM 进入 trap.S，保存当前执行流的上下文
      └─ __am_irq_handle       AM 将这次异常识别为 EVENT_YIELD，调用已注册的事件处理函数
         └─ schedule(ev, prev) AM 传入刚保存的上下文，取回下一份要恢复的上下文
            └─ f(arg)          kcontext 指定从 f 的入口开始执行
               ├─ putch(...)   arg 为 1 时打印 A，为 2 时打印 B
               ├─ for (...) ;  执行空循环，稍作延时
               └─ yield()      主动让出 CPU，再次触发调度

**PCB 进程控制块**

```cpp
typedef union {
  uint8_t stack[STACK_SIZE];  // 线程的栈
  struct { Context *cp; };    // context point, 指向恢复此线程的上下文
} PCB;
```

**schdule**

```cpp 
static Context *schedule(Event ev, Context *prev) {
  current->cp = prev;                                 // 保存A的上下文
  current = (current == &pcb[0] ? &pcb[1] : &pcb[0]); // 切换到B
  return current->cp;                                 // 返回B的上下文
}
```

**kernel context 内核上下文**

创建线程的初始上下文

```cpp 
Context *kcontext(Area kstack, void (*entry)(void *), void *arg) {
  Context *c  = (Context *)(kstack.end - sizeof(Context));    // 从栈顶向下留出一个Context的空间
  c->mepc = (uintptr_t)entry;                                 // entry地址存入上下文，恢复时CPU从entry 开始执行
  c->mstatus = 0x1800;                                        // 设置机器状态寄存器
  c->gpr[10] = (uintptr_t)arg;                                // 通过 a0（x10）向 entry 传入第一个参数
  return c; 
}

```
高地址
+---------------+ <---- kstack.end = &pcb[0] + 1
|               |
|    Context    |       80 B
|               |
+---------------+ <--+  kstack.end - sizeof(Context)
|       ↓       |    |
|               |    |
|   可用栈空间   |    |
|               |    |
|               |    |
+---------------+    |
|      cp       | ---+  4 B
+---------------+ <---- kstack.start = pcb[0].stack
低地址
```

****

**内核线程的参数**

trap.S 如何通过 a0 传递上下文地址

```asm
mv a0, sp             # 将当前上下文地址放入a0,作为参数
call __am_irq_handle  # a0 保存返回值，即选中的上下文地址
mv sp, a0             # 让sp指向handle返回的上下文地址  
```

```cpp
Context* __am_irq_handle(Context *c){    // 传参，对应 mov a0, sp 
  c = user_handler(ev, c);  // 调用 schedule，返回后 c 等于 pcb[1].cp
  // ...
  return c;                 // 把 B 的 Context * 返回给汇编, 对应 mov sp, a0
}
```

## 在NPC中添加CSR

### csr 寄存器

mcycle 
mvendorid 
mvarchid 
mepc 
mcause 
mtvec

**csr 读写属性**

- WPRI: 一个CSR的某些为被规定成保留位;
- WLRL：软件只写合法编码
- WARL：软件可写任意编码，硬件保证读回合法编码。mepc 是WARL，，mepc[1:0] 必须恒为 00


### csr 指令

**csrrw**

eg: `csrw mepc, t0` 伪指令 -> `csrrw x0, mepc, t0`

`CSR = R(rs1); R(rd) = CSR`

**csrrs**

eg: `csrr t0, mepc` 伪指令 -> `csrrs t0, mepc, x0`

`CSR(s) = CSR | R(rs1), R(rd) = CSR`


### 在 npc 中实现 ecall  和 mret 

**架构状态更新：ecall同时设置mcause和mepc**

定义一组trapIO, 在ecall指令是拉高en; 从WBU写回CSR

```scala 
//NPC.scala
csr.io.trap  := wbu.io.csr_trap

//CSR.scala
class csrTrapIO extends Bundle{
  val en    = Input(Bool()) 
  val pc    = Input(UInt(32.W))
  val code  = Input(UInt(32.W))
}

when(io.trap.en) {
  mepc   := io.trap.pc
  mcause := io.trap.code
}
```

**PC 重定向**

- ecall 跳转到mtvec中存放的异常入口
- mret  跳转到mepc中存放的地址

复用之前ExuOut的redirect路径， 修改控制流的指令共用一条重定向路径

jal    ──┐
jalr   ──┤
branch ──┼──► redirect ──► IFU
ecall  ──┤
mret   ──┘

```scala
io.out.bits.redirect        := (isMret || isEcall || isJal || isJalr || branchTaken) && io.invalid
io.out.bits.redirect_target := Mux(isEcall || isMret , io.in.bits.csr_rdata, jump_target)
```


### 测试

- `make -C my-test/asm TEST=ecall run MAXCYCLE=10000`

**am-kernal**
- `make -C am-kernels/tests/am-tests/ mainargs=i ARCH=riscv32e-npc run` 
- yield-os: `make -C am-kernels/kernels/yield-os ARCH=riscv32e-npc run`
- DIFFTEST 失败: NEMU不支持UART和CLINT地址访存

## RT-thread 

**整体层次关系**
┌─────────────────────────────────────────────┐
│                 应用程序                     │
│          Shell  Hello  其他应用              │
├─────────────────────────────────────────────┤
│                 RT-Thread                   │
│     线程管理、调度、内存管理、设备管理         │
├─────────────────────────────────────────────┤
│           BSP (abstract-machine)            │
│          将 RT-Thread 接口适配到 AM          │
├─────────────────────────────────────────────┤
│              Abstract Machine               │
│          TRM、IOE、CTE、VME、MPE             │
├──────────────────────┬──────────────────────┤
│         NEMU         │         NPC          │
│      C语言模拟器      │      RTL处理器        │
│                      │                      │
│      模拟指令执行      │      电路执行指令    │
└──────────────────────┴──────────────────────┘

**yield-os 对比 RT-Thread**

| 功能           | yield-os                | RT-Thread                  |
|----------------|-------------------------|----------------------------|
| 线程控制块     | PCB                     | struct rt_thread           |
| 上下文指针     | pcb->cp                 | thread->sp                 |
| 创建初始上下文  | kcontext()              | rt_hw_stack_init()         |
| 调度策略       | A、B 交替               | 根据优先级、就绪状态等选择    |
| 调度函数       | schedule()              | rt_schedule()              |
| 首次启动线程   | yield() 配合 schedule() | rt_hw_context_switch_to()  |
| 线程之间切换   | yield() 配合 schedule() | rt_hw_context_switch()     |
| 底层上下文机制 | AM 的 CTE               | AM 的 CTE                  |

**BSP Board Support Package**

将RT-Thread 所用的接口：`rt_hw_stack_init` 适配到AM 所提供的创建上下文的函数

| 功能 | RT-Thread 接口 | AM 接口 |
|---|---|---|
| 创建上下文 | rt_hw_stack_init() | kcontext() | 
| 首次启动线程 | rt_hw_context_switch_to() | yield() | 
| 线程切换 | rt_hw_context_switch() | yield() | 

### RT-thread 测试

```
cd ../rt-thread-am/bsp/abstract-machine
make ARCH=riscv32e-nemu run
make ARCH=riscv32e-npc  run 
```


## 其他问题


### mret PC 重定向

**Q:** ecall中保存的是自己的mepc, mret如何跳转到mepc + 4  
**A:**
1. ecall设置自己的pc到mepc跳转到异常入口__am_asm_trap。
2. 跳转到异常入口__am_asm_trap 
3. 保存上下文到栈上，包括mepc
4. 异常处理程序根据事件码将栈上的mepc + 4 [关键]
5. 执行事件处理函数如simple_trap, schdule 
6. 异常处理结束，将站上的上下文恢复到寄存器 
7. 此时mret获取的mecp已经更新


### my-test/ecall_mret.s 报错

`make -C my-test/asm TEST=ecall run`
 
**报错**: NPC stopped before program completion
**分析**: `my-test/asm` 因为多用于波形分析，设定了默认的MAXCYCLE; 
**改动**：完善`NPC.cpp`报错total_cycles=128 >= MAX_CYCLE=128; 增大默认MAXCYCLE


### 异常处理时机

**异常处理时，应该在哪个阶段更新架构状态、重定向 PC？**

当前多周期 NPC 沿用其他指令的处理方式，由 EXU 生成 PC 重定向信号，WBU 控制 CSR 写回。执行 `ecall` 时，PC、`mepc` 和 `mcause` 在同一个时钟上升沿更新。
升级为流水线后，需要结合 CSR 数据相关、流水线冲刷和精确异常，重新考虑并调整两者的处理时机。详见[异常处理时机](other/异常处理时机.md)。

### 添加csr后difftest失败

**现象**　NEMU 取指超内存范围。
**原因**　NEMU `CPUState` 添加CSR后，NPC未及时同步；同时两侧的GPR数量不一致
**解决**　`nemu/src/cpu/difftest/ref.c`中`difftest_regcpy`改为memcpy, 而不是写死32寄存器; 同时NPC `CPUState` 中添加CSR

**difftest 比较csr**: `difftest_checkregs()`中添加`check_csr()` 

### DIFFTEST 跳过MMIO访存

**问题** NEMU不支持MMIO地址的访存，包括UART,CLINT; 导致报访存越界
**解决** 1. LSU识别MMIO访存并在WBU通过Simretire传递给cpp侧 2.difftest_step内检查is_skip_ref跳过REF执行并同步寄存器