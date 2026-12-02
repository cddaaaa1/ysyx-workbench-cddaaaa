package npc

import chisel3._
import chisel3.util.Decoupled

class IduOut extends Bundle{
  val ctrl_signals = new CtrlSignals
  val rd1          = Output(UInt(32.W))
  val rd2          = Output(UInt(32.W))
  val rd_idx       = Output(UInt(5.W))
  val pc           = Output(UInt(32.W))
  val inst         = Output(UInt(32.W))
  val imm_ext      = Output(UInt(32.W))
  val is_ebreak    = Bool()
}

class IDU extends Module {
  val io = IO(new Bundle {
    val in  = Flipped(Decoupled(new IfuOut))
    val out = Decoupled(new IduOut)
    val gpr = Flipped(new gprReadIO)
  })

  val decoder = Module(new DECODER)
  decoder.io.inst          := io.in.bits.inst
  io.out.bits.ctrl_signals := decoder.io.signals

  val imm = Module(new IMM)
  imm.io.inst         := io.in.bits.inst
  imm.io.imm_type     := decoder.io.signals.idu.imm_type
  io.out.bits.imm_ext := imm.io.imm_ext
  io.out.bits.pc      := io.in.bits.pc
  io.out.bits.inst    := io.in.bits.inst

  io.gpr.raddr1   := io.in.bits.inst(18, 15)
  io.gpr.raddr2   := io.in.bits.inst(23, 20)
  io.out.bits.rd1 := io.gpr.rdata1
  io.out.bits.rd2 := io.gpr.rdata2

  io.out.bits.rd_idx    := io.in.bits.inst(11, 7)
  io.out.bits.is_ebreak := (io.in.bits.inst === "b00000000000100000000000001110011".U)

  io.in.ready  := io.out.ready
  io.out.valid := io.in.valid
}
