package npc

import chisel3._

class MEM extends ExtModule {
  val clk = IO(Input(Clock()))
  val rst = IO(Input(Bool()))
  val io = FlatIO(new AXI4Slave)
  addPath("src/main/Device/MEM.sv")
}

class UART extends ExtModule {
  val clk = IO(Input(Clock()))
  val rst = IO(Input(Bool()))
  val io = FlatIO(new AXI4Slave)
  addPath("src/main/Device/UART.sv")
}

class CLINT extends ExtModule {
  val clk = IO(Input(Clock()))
  val rst = IO(Input(Bool()))
  val io = FlatIO(new AXI4Slave)
  addPath("src/main/Device/CLINT.sv")
}
