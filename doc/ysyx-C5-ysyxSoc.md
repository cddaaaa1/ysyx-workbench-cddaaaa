# C5 ysyxSoc 

## 接入 ysyxSoc 并测试mrom 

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
断点看到首条提交是 pc=0x80000000,inst=0x00000000;想要取的mrom位于 0x30000000,说明PC 复位错误，没取到指令
