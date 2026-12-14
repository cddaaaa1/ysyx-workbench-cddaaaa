package npc

import chisel3._

class gprReadIO() extends Bundle{
  val raddr1 = Input(UInt(4.W))
  val raddr2 = Input(UInt(4.W))
  val rdata1 = Output(UInt(32.W))
  val rdata2 = Output(UInt(32.W))
}

class gprWriteIO() extends Bundle{
  val waddr  = Input(UInt(4.W))
  val wdata  = Input(UInt(32.W))
  val wen    = Input(Bool())
}

class gprIO() extends Bundle{
  val read  = new gprReadIO()
  val write = new gprWriteIO()
  val a0    = Output(UInt(32.W)) // exit code for ebreak
}

class GPR extends Module{
  val io = IO(new gprIO)

  val rf = Mem(16, UInt(32.W))

  when(io.write.wen && (io.write.waddr =/= 0.U)) {
    rf(io.write.waddr) := io.write.wdata
  }

  io.read.rdata1 := Mux(io.read.raddr1 === 0.U, 0.U, rf(io.read.raddr1))
  io.read.rdata2 := Mux(io.read.raddr2 === 0.U, 0.U, rf(io.read.raddr2))

  io.a0 := rf(10.U(4.W))
}
