package npc

import chisel3._

abstract class AXI4Port(master: Boolean) extends Bundle {
  private def fromMaster[T <: Data](t: T): T = if (master) Output(t) else Input(t)
  private def fromSlave[T <: Data](t: T): T = if (master) Input(t) else Output(t)

  // AR
  val araddr  = fromMaster(UInt(32.W))
  val arid    = fromMaster(UInt(4.W))
  val arlen   = fromMaster(UInt(8.W))
  val arsize  = fromMaster(UInt(3.W))
  val arburst = fromMaster(UInt(2.W))
  val arvalid = fromMaster(Bool())
  val arready = fromSlave(Bool())

  // R
  val rdata   = fromSlave(UInt(32.W))
  val rresp   = fromSlave(UInt(2.W))
  val rid     = fromSlave(UInt(4.W))
  val rlast   = fromSlave(Bool())
  val rvalid  = fromSlave(Bool())
  val rready  = fromMaster(Bool())

  // AW
  val awaddr  = fromMaster(UInt(32.W))
  val awid    = fromMaster(UInt(4.W))
  val awlen   = fromMaster(UInt(8.W))
  val awsize  = fromMaster(UInt(3.W))
  val awburst = fromMaster(UInt(2.W))
  val awvalid = fromMaster(Bool())
  val awready = fromSlave(Bool())

  // W
  val wdata   = fromMaster(UInt(32.W))
  val wstrb   = fromMaster(UInt(4.W))
  val wlast   = fromMaster(Bool())
  val wvalid  = fromMaster(Bool())
  val wready  = fromSlave(Bool())

  // B
  val bresp   = fromSlave(UInt(2.W))
  val bid     = fromSlave(UInt(4.W))
  val bvalid  = fromSlave(Bool())
  val bready  = fromMaster(Bool())
}

class AXI4Master extends AXI4Port(master = true) {
  def setMasterDefaults(): Unit = {
    araddr  := 0.U
    arid    := 0.U
    arlen   := 0.U
    arsize  := 0.U
    arburst := 0.U
    arvalid := false.B
    rready  := false.B
    awaddr  := 0.U
    awid    := 0.U
    awlen   := 0.U
    awsize  := 0.U
    awburst := 0.U
    awvalid := false.B
    wdata   := 0.U
    wstrb   := 0.U
    wlast   := false.B
    wvalid  := false.B
    bready  := false.B
  }
}

class AXI4Slave extends AXI4Port(master = false) {
  def setSlaveDefaults(): Unit = {
    arready := false.B
    rdata   := 0.U
    rresp   := 0.U
    rid     := 0.U
    rlast   := false.B
    rvalid  := false.B
    awready := false.B
    wready  := false.B
    bresp   := 0.U
    bid     := 0.U
    bvalid  := false.B
  }
}

object AXI4Connect {
  def connectAR(master: AXI4Master, slave: AXI4Slave): Unit = {
    master.araddr  := slave.araddr
    master.arid    := slave.arid
    master.arlen   := slave.arlen
    master.arsize  := slave.arsize
    master.arburst := slave.arburst
    master.arvalid := slave.arvalid
    slave.arready  := master.arready
  }

  def connectR(master: AXI4Master, slave: AXI4Slave): Unit = {
    slave.rdata  := master.rdata
    slave.rresp  := master.rresp
    slave.rid    := master.rid
    slave.rlast  := master.rlast
    slave.rvalid := master.rvalid
    master.rready := slave.rready
  }

  def connectAW(master: AXI4Master, slave: AXI4Slave): Unit = {
    master.awaddr  := slave.awaddr
    master.awid    := slave.awid
    master.awlen   := slave.awlen
    master.awsize  := slave.awsize
    master.awburst := slave.awburst
    master.awvalid := slave.awvalid
    slave.awready  := master.awready
  }

  def connectW(master: AXI4Master, slave: AXI4Slave): Unit = {
    master.wdata  := slave.wdata
    master.wstrb  := slave.wstrb
    master.wlast  := slave.wlast
    master.wvalid := slave.wvalid
    slave.wready  := master.wready
  }

  def connectB(master: AXI4Master, slave: AXI4Slave): Unit = {
    slave.bresp  := master.bresp
    slave.bid    := master.bid
    slave.bvalid := master.bvalid
    master.bready := slave.bready
  }

  def connectRead(master: AXI4Master, slave: AXI4Slave): Unit = {
    connectAR(master, slave)
    connectR(master, slave)
  }

  def connectWrite(master: AXI4Master, slave: AXI4Slave): Unit = {
    connectAW(master, slave)
    connectW(master, slave)
    connectB(master, slave)
  }
}
