package npc

import chisel3._

class AXI4Lite extends Bundle {
  // AR
  val araddr  = Input(UInt(32.W))
  val arvalid = Input(Bool())
  val arready = Output(Bool())
  // R
  val rdata  = Output(UInt(32.W))
  val rresp  = Output(UInt(2.W))
  val rvalid = Output(Bool())
  val rready = Input(Bool())
  // AW
  val awaddr  = Input(UInt(32.W))
  val awvalid = Input(Bool())
  val awready = Output(Bool())
  // W
  val wdata  = Input(UInt(32.W))
  val wstrb  = Input(UInt(4.W))
  val wvalid = Input(Bool())
  val wready = Output(Bool())
  // B
  val bresp  = Output(UInt(2.W))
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

object AXI4LiteConnect {
  def connectAR(upstream: AXI4Lite, downstream: AXI4Lite): Unit = {
    downstream.araddr  := upstream.araddr
    downstream.arvalid := upstream.arvalid
    upstream.arready   := downstream.arready
  }

  def connectR(upstream: AXI4Lite, downstream: AXI4Lite): Unit = {
    upstream.rdata    := downstream.rdata
    upstream.rresp    := downstream.rresp
    upstream.rvalid   := downstream.rvalid
    downstream.rready := upstream.rready
  }

  def connectAW(upstream: AXI4Lite, downstream: AXI4Lite): Unit = {
    downstream.awaddr  := upstream.awaddr
    downstream.awvalid := upstream.awvalid
    upstream.awready   := downstream.awready
  }

  def connectW(upstream: AXI4Lite, downstream: AXI4Lite): Unit = {
    downstream.wdata  := upstream.wdata
    downstream.wstrb  := upstream.wstrb
    downstream.wvalid := upstream.wvalid
    upstream.wready   := downstream.wready
  }

  def connectB(upstream: AXI4Lite, downstream: AXI4Lite): Unit = {
    upstream.bresp    := downstream.bresp
    upstream.bvalid   := downstream.bvalid
    downstream.bready := upstream.bready
  }

  def connectRead(upstream: AXI4Lite, downstream: AXI4Lite): Unit = {
    connectAR(upstream, downstream)
    connectR(upstream, downstream)
  }

  def connectWrite(upstream: AXI4Lite, downstream: AXI4Lite): Unit = {
    connectAW(upstream, downstream)
    connectW(upstream, downstream)
    connectB(upstream, downstream)
  }
}
