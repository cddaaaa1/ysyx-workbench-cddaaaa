package npc

import chisel3._
import chisel3.util._

class IfuOut extends Bundle {
  val inst = UInt(32.W)
  val pc   = UInt(32.W)
}

class IFU extends Module {
  val io = IO(new Bundle {
    val out = Decoupled(new IfuOut)
    val mem = Flipped(new MemIO)

    val redirect        = Input(Bool())
    val redirect_target = Input(UInt(32.W))
  })

  val pcReg = RegInit(0x80000000L.U(32.W))
  io.mem.clk   := clock
  io.mem.addr  := pcReg
  io.mem.ren   := io.out.valid
  io.mem.wen   := false.B
  io.mem.wdata := 0.U
  io.mem.wmask := 0.U

  io.out.valid     := !reset.asBool
  io.out.bits.inst := io.mem.rdata
  io.out.bits.pc   := pcReg

  val pcPlus4 = pcReg + 4.U
  val nextPc  = Mux(io.redirect, io.redirect_target, pcPlus4)

  when(io.out.valid && io.out.ready) {
    pcReg := nextPc
  }
}
