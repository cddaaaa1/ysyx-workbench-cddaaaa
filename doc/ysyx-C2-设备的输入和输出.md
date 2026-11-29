# C2-设备的输入和输出

## GUI输入输出

### 时钟

`make -C am-kernels/tests/am-tests ARCH=native mainargs=t run`

核心为两个函数：`io_read(AM_TIMER_UPTIME)` 调用AM中IO接口函数`__am_timer_uptime`提供运行经过时间 ， `io_read(AM_TIMER_RTC)` 读取日历时间

以下用 ` io_read(AM_TIMER_UPTIME)` 为例，梳理从宏展开、IOE 接口，到底层时钟函数的调用链。
```c
// am-kernels/tests/am-tests/src/tests/rtc.c: 
while(io_read(AM_TIMER_UPTIME).us / 1000000 < sec) ;

// abstract-machine/klib/include/klib-macros.h
#define io_read(reg) ({ reg##_T __io_param; ioe_read(reg, &__io_param); __io_param; })
// 展开后 ({ AM_TIMER_UPTIME_T __io_param; ioe_read(AM_TIMER_UPTIME, &__io_param); __io_param; }).us

// abstract-machine/am/src/native/ioe.c:77
void ioe_read(int reg, void *buf) {do_io(reg, buf);}

static void do_io(int reg, void *buf) {  
  if (!ioe_init_done) {
    __am_ioe_init();   
  }
  ((handler_t)lut[reg])(buf);  //展开为 __am_timer_uptime(buf); 
}

// abstract-machine/am/src/native/ioe/timer.c:22
void __am_timer_uptime(AM_TIMER_UPTIME_T *uptime) {
  struct timeval now;
  gettimeofday(&now, NULL);
  long seconds = now.tv_sec - boot_time.tv_sec;  //  boot_time 是文件内保存的变量，在时钟__am_timer_init时赋值
  long useconds = now.tv_usec - boot_time.tv_usec;
  uptime->us = seconds * 1000000 + (useconds + 500);
}
```

### 按键

`make -C am-kernels/tests/am-tests ARCH=native mainargs=k run`

```c 
// am-kernels/tests/am-tests/src/tests/keyboard.c:28

typedef struct {
  bool keydown;  // true 表示按下，false 表示释放
  int keycode;   // 哪个键，例如 AM_KEY_A。
} AM_INPUT_KEYBRD_T;

if (has_kbd) {
  while (1) {
    AM_INPUT_KEYBRD_T ev = io_read(AM_INPUT_KEYBRD); // 返回一个AM_INPUT_KEYBRD_T 结构体
    if (ev.keycode == AM_KEY_NONE) break;
    printf("Got  (kbd): %s (%d) %s\n",
           names[ev.keycode], ev.keycode,
           ev.keydown ? "DOWN" : "UP");
  }
}
```

### 显示

`make -C am-kernels/tests/am-tests ARCH=native mainargs=v run`

```c 
void video_test() {
  //...
  
  while (1) {
    unsigned long upt = io_read(AM_TIMER_UPTIME).us / 1000; 
    if (upt - last > 1000 / FPS) { // 距离上次打印多久
      update();         // 重新计算画布每个像素的值 canvas[N][N] 
      redraw();         // 
      last = upt;
      fps ++;
    }

  //...
  }
}

// 向屏幕(x * w, y * h)坐标处绘制w*h的矩形图
io_write(AM_GPU_FBDRAW, x * w, y * h, color_buf, w, h, false); 
```

### 屏幕保护程序
```c
void draw(uint32_t color) {
  // change the code below  
  static uint32_t color_buf[400 * 300];
  for (int i = 0; i < 400 * 300; i++) {
    color_buf[i] = color;
  }
  io_write(AM_GPU_FBDRAW, 0, 0, color_buf, 400, 300, true); // 再屏幕（0 , 0） 绘制大小为400*300的矩形图 
}
```

## NEMU 输入输出

### 端口映射I/O 
为设备寄存器分配独立的端口号，CPU 通过专门的 I/O 指令访问它们。
```
movb $0x41, %al   # 把数值 0x41 放进 CPU 的 AL 8位寄存器
movl $0x3f8, %edx # 把数值 0x3f8 放进 CPU 的 EDX 寄存器
outb %al, (%dx)   # 把 AL 中的 一个字节，写入 DX 指定的 I/O 端口
```

### 內存映射I/O （MMIO）
将设备寄存器或存储区域映射到物理地址空间，CPU 通过普通访存指令访问它们。
```
memset((void *)0xa1000000, 0, SCR_SIZE);  # 从地址 0xa1000000 开始，连续把 SCR_SIZE 个字节写成 0
```

### volatile 关键词

```c 
void fun() {
  extern unsigned char _end;  // _end是什么?
  volatile unsigned char *p = &_end;
  *p = 0;
  while(*p != 0xff);
  *p = 0x33;
  *p = 0x34;
  *p = 0x86;
}
```

**实验：** 使用 gcc -O2 -c 编译， -c 跳过链接因为没有main，通过 objdump -dr 对比有无 volatile 时的反汇编。

| 对比项 | 有 volatile | 无 volatile |
|---|---|---|
| 循环读取 | 每轮重新读取目标地址 | 不再读取，变成原地跳转 |
| 后续三次写入 | 保留三次写入 | 因循环无法退出而全部删除 |

**分析：** 没有 volatile 时，编译器按普通内存访问进行优化，认为写入的 0 在循环中不会改变。如果 p 指向设备寄存器，设备可能自行更新其值，但优化后的循环不再读取该地址，导致程序无法发现变化，行为不符合预期。


### 将输入输出抽象成IOE
```c 
AM_INPUT_KEYBRD_T ev = io_read(AM_INPUT_KEYBRD);

// 宏展开后
AM_INPUT_KEYBRD_T ev = ({
  AM_INPUT_KEYBRD_T __io_param;           // 创建临时结构体 __io_param
  ioe_read(AM_INPUT_KEYBRD, &__io_param); // 调用 ioe_read()，把按键信息写进临时结构体
  __io_param;                             // 将临时结构体的值赋给 ev
});

```

### 串口

`make -C am-kernels/kernels/hello/ ARCH=riscv32-nemu run`

- hello 调用 putch() 输出字符
- AM 提供的putch为：
```c 
void putch(char ch) {
  outb(SERIAL_PORT, ch);
}

static inline void outb(uintptr_t addr, uint8_t data) {
  *(volatile uint8_t *)addr = data; //
}
```
- NEMU 执行sb的调用路径
| 函数 | 功能 |
|---|---|
| vaddr_write() | 虚拟地址写入入口，当前直接调用 paddr_write() |
| paddr_write() | 判断地址是否属于普通 RAM；属于则写 RAM，否则在启用设备时调用 mmio_write() |
| mmio_write() | 调用 fetch_mmio_map() 查找设备映射，再交给 map_write() |
| fetch_mmio_map() | 根据地址查找对应的设备映射，返回 IOMap 指针；找不到则返回 NULL |
| map_write() | 检查地址、计算偏移、写入设备缓冲区，再调用已注册的回调 |
| serial_io_handler() | 串口回调，取出写入的字符，调用 serial_putc() |
| serial_putc() | 普通宿主机配置下，通过 putc(ch, stderr) 输出字符 |


### printf 实现

printf() 通过 va_list 获取可变参数，由 format() 解析格式字符串并转换数据，再通过 console_emit() 逐字符调用 putch()，最终经 NEMU 模拟串口输出到终端。

- %d 有符号十进制

- %u 无符号十进制

- %x 无符号十六进制

- %04x 无符号十六进制，少于4位补零

- %c 

- %3d 

测试程序位于`my-test/tests/` 

### NEMU 时钟 AM

**AM通过MMIO读取时钟的链路**

```
AM的抽象接口函数__am_timer_uptime调用inl(RTC_ADDR + 4)读取时钟高位寄存器  
                ↓
CPU 执行lw指令，NEMU 模拟这次读取
                ↓
vaddr_read()：接收虚拟地址读取
                ↓
paddr_read()：判断地址属于设备区域
                ↓
mmio_read()：找到时钟设备映射
                ↓
map_read()：调用时钟回调rtc_io_handler()以更新时间缓冲区，传入 false 表示读
                ↓
map_read()：读取缓冲区中的高 32 位，并返回
```

**NEMU的timer.c: 模拟时钟设备**
```c
// 时钟的处理函数
static void rtc_io_handler(uint32_t offset, int len, bool is_write) {
  assert(offset == 0 || offset == 4);
  if (!is_write && offset == 4) {
    uint64_t us = get_time(); 
    rtc_port_base[0] = (uint32_t)us; // 低位 RTC 寄存器
    rtc_port_base[1] = us >> 32;     // 高位 RTC 寄存器
  }
}
```

**AM的timer.c: 访问时钟寄存器**

```c
static uint64_t boot_time = 0;
static uint64_t get_time(){
  uint32_t rtc_high = inl(RTC_ADDR + 4);
  uint32_t rtc_low = inl(RTC_ADDR);
  uint64_t time = ((uint64_t)rtc_high << 32) | rtc_low;
  return time;
}
void __am_timer_init() {
  boot_time = get_time();
}
void __am_timer_uptime(AM_TIMER_UPTIME_T *uptime) {
  uint64_t cur_time = get_time(); 
  uptime->us = cur_time - boot_time;
} 
```

**Q：为什么读取时钟时，需要先读取高 32 位，再读取低 32 位？**

时钟回调`rtc_io_handler()`中判断`(!is_write && offset == 4)`规定读取低位时不会更新时间。先高后低能保证两部分来同一次更新。

### NEMU 跑多块

**dhrystone**
`make -C am-kernels/benchmarks/dhrystone ARCH=riscv32-nemu run`

228 Marks

**coremark**
`make -C am-kernels/benchmarks/coremark ARCH=riscv32-nemu run`
389 - 531 Marks

**microbench-test**
`make -C am-kernels/benchmarks/microbench ARCH=riscv32-nemu mainargs=test run`
PASS

**microbench-ref**
`make -C am-kernels/benchmarks/microbench ARCH=riscv32-nemu mainargs=ref run`
657 Marks

**Q:benchmark是如何读取时钟信息的**

```c
//am-kernels/benchmarks/dhrystone/dry.c:357
static uint32_t uptime_ms() { return io_read(AM_TIMER_UPTIME).us / 1000; }
```

### 运行红白机模拟器


### Dtrace 

在`nemu/src/device/io/map.c` 中 `map_read()`添加打印语句


### NEMU 键盘 

```c 
#define KEYDOWN_MASK 0x8000
void __am_input_keybrd(AM_INPUT_KEYBRD_T *kbd) {
  uint32_t am_scancode = inl(KBD_ADDR); 
  kbd->keydown = (am_scancode & KEYDOWN_MASK) != 0;
  kbd->keycode = am_scancode & ~KEYDOWN_MASK;
}
```

### NEMU VGA 显示

#### 架构

**VGA设备空间**

- VGACTL_ADDR：屏幕大小
- SYNC_ADDR：同步标志
- FB_ADDR: 帧缓存(framebuffer)


#### 屏幕大小

**读取屏幕配置的链路**

```
io_read(AM_GPU_CONFIG) 调用 inl(VGACTL_ADDR) 读屏幕大小寄存器
          ↓
CPU 执行lw指令，NEMU 模拟这次读取
          ↓
vaddr_read() → paddr_read() → mmio_read() → map_read()
          ↓
读出NEMU保存的宽高
          ↓
AM 拆出 width、height，返回应用
```

**软件侧（AM）**

```c
void __am_gpu_config(AM_GPU_CONFIG_T *cfg) {
  uint32_t size = inl(VGACTL_ADDR);
  *cfg = (AM_GPU_CONFIG_T) {
    .present = true, .has_accel = false,
    .width  = size >> 16,     
    .height = size & 0xffff,
    .vmemsz = 0
  };
}
```

**硬件侧（NEMU）**

```c 
// nemu/src/device/vga.c:85
void init_vga(){
  vgactl_port_base[0] = (screen_width() << 16) | screen_height();
  // ...
}
```

#### 同步屏幕

**刷新窗口的链路**

```
AM: io_write(AM_GPU_FBDRAW, ..., true)，outl(SYNC_ADDR, 1);
                  ↓    同样经过 MMIO 写入链路
NEMU：vgactl_port_base[1] 被写为 1
                  ↓
NEMU: device_update()：检查是否到达设备更新时间
                  ↓
NEMU: vga_update_screen()：检查同步标志
                  ↓
update_screen()：将显存内容显示到窗口
```

**软件侧（AM）**

```c 
void __am_gpu_fbdraw(AM_GPU_FBDRAW_T *ctl) {
  if (ctl->sync) {      
    outl(SYNC_ADDR, 1);  // 向同步寄存器写入1
  }
}
```

**硬件侧（NEMU）**

```c 
void vga_update_screen() {
  if (vgactl_port_base[1] != 0) { // 当同步寄存器不为零时
    IFDEF(CONFIG_VGA_SHOW_SCREEN, update_screen()); // 刷新屏幕
    vgactl_port_base[1] = 0; //将同步寄存器置零
  }
}
```

#### 写入画面

**写入画面的链路**


**软件侧（AM）**

```c
void __am_gpu_fbdraw(AM_GPU_FBDRAW_T *ctl) {
  uint32_t size = inl(VGACTL_ADDR);
  int screen_w = size >> 16;

  uint32_t *pixels = ctl->pixels;                 // 读源图片
  uint32_t *fb = (uint32_t *)(uintptr_t)FB_ADDR;  // 显存起始地址转换成指针

  for (int row = 0; row < ctl->h; row++) {
    for (int col = 0; col < ctl->w; col++) {      // 一次访问源图片的每行每列
      int src_index = row * ctl->w + col;

      //ctl->x 和 ctl->y 是这次要画的矩形，其左上角在屏幕上的坐标，及图片起点
      int dst_index = (ctl->y + row) * screen_w + ctl->x + col;  // 计算对应的frambuffer 数组下标
      fb[dst_index] = pixels[src_index];
    }
  }

  if (ctl->sync) {
    outl(SYNC_ADDR, 1);
  }
}
```

**如何计算屏幕framebuffer数组下标**

```
图片：
A B C
D E F

放到屏幕后：

       x=0 1 2 3 4 5 6 7
y=0      . . . . . . . .
y=1      . . A B C . . .
y=2      . . D E F . . .
```
- 图片起点：ctl->x = 2、ctl->y = 1。
- E 在图片内部：col = 1、row = 1。
- 因此 E 在屏幕上：横坐标 ctl->x + col = 3，纵坐标 ctl->y + row = 2。
- 从屏幕第一个像素开始，找到E需要先跳过2整整行，及 （ctl->y + row）* screen_w 个像素，然后再跳过3（ctl->x + col）个像素


## NPC 输入输出

### NPC 添加串口和时钟

**AM侧**

```c
void putch(char ch) {
  *(volatile uint32_t *) SERIAL_PORT = ch;  // outl(SERIAL_PORT,ch); 
}
```

**npc侧-pmem**

```c
void pmem_write(uint32_t waddr, uint32_t wdata, char wmask)
{
  if (waddr == SERIAL_PORT) {
    fputc(wdata & 0xff,stderr);
    return;
  }

//......
} 
```

### NPC 添加时钟

**AM侧**

和NEMU相同，读`RTC_ADDR`, `RTC_ADDR + 4` 分别获得时钟低32位和高32位

**npc侧-pmem**

```c
uint32_t pmem_read(uint32_t raddr)
{	

  if (raddr == 0x20000000) { return get_time() & 0xffffffff;}
  else if (raddr == 0x20000004) { return get_time() >> 32; }
  // ......
}
```

### 运行字符版本红白机

成功运行字符版本，暂不支持键盘和VGA显示
