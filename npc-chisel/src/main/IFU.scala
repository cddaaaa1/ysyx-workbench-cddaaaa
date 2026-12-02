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

    val redirect        = Input(Bool())
    val redirect_target = Input(UInt(32.W))
  })

  val pcReg = RegInit(0x80000000L.U(32.W))
  val mem   = Module(new MEM)
  mem.io.clk   := clock
  mem.io.addr  := pcReg
  mem.io.ren   := io.out.valid
  mem.io.wen   := false.B
  mem.io.wdata := 0.U
  mem.io.wmask := 0.U

  io.out.valid     := !reset.asBool
  io.out.bits.inst := mem.io.rdata
  io.out.bits.pc   := pcReg

  val pcPlus4 = pcReg + 4.U
  val nextPc  = Mux(io.redirect, io.redirect_target, pcPlus4)

  when(io.out.valid && io.out.ready) {
    pcReg := nextPc
  }
}
