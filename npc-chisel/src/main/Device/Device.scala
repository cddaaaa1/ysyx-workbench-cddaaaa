package npc

import chisel3._

class AXI4Lite extends Bundle{
  //AR
  val araddr = Input(UInt(32.W))
  val arvalid = Input(Bool())
  val arready = Output(Bool())
  //R
  val rdata = Output(UInt(32.W))
  val rresp = Output(UInt(2.W))
  val rvalid = Output(Bool())
  val rready = Input(Bool())
  //AW
  val awaddr = Input(UInt(32.W))
  val awvalid = Input(Bool())
  val awready = Output(Bool())
  //W
  val wdata = Input(UInt(32.W))
  val wstrb = Input(UInt((32/8).W))
  val wvalid = Input(Bool())
  val wready = Output(Bool())
  //B
  val bresp = Output(UInt(2.W))
  val bvalid = Output(Bool())
  val bready = Input(Bool())

  def setSlaveDefaults(): Unit = {
    arready := false.B
    rvalid  := false.B
    rdata   := 0.U
    rresp   := 0.U
    awready := false.B
    wready  := false.B
    bvalid  := false.B
    bresp   := 0.U
  }

  def setMasterDefaults(): Unit = {
    arvalid := false.B
    araddr  := 0.U
    rready  := false.B
    awvalid := false.B
    awaddr  := 0.U
    wvalid  := false.B
    wdata   := 0.U
    wstrb   := 0.U
    bready  := false.B
  }
}

class MEM extends ExtModule {
  val clk = IO(Input(Clock()))
  val rst = IO(Input(Bool()))
  val io = FlatIO(new AXI4Lite)
  addPath("src/main/Device/MEM.sv")
}

class UART extends ExtModule {
  val clk = IO(Input(Clock()))
  val rst = IO(Input(Bool()))
  val io = FlatIO(new AXI4Lite)
  addPath("src/main/Device/UART.sv")
}
