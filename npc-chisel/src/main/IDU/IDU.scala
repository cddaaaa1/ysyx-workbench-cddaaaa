package npc

import chisel3._
import chisel3.util.{Decoupled, MuxCase}

class IduOut extends Bundle{
  val ctrl_signals = new CtrlSignals
  val rd1          = Output(UInt(32.W))
  val rd2          = Output(UInt(32.W))
  val rd_idx       = Output(UInt(5.W))
  val pc           = Output(UInt(32.W))
  val inst         = Output(UInt(32.W))
  val imm_ext      = Output(UInt(32.W))
  val csr_addr     = Output(UInt(12.W))
  val csr_rdata    = Output(UInt(32.W))
  val is_ebreak    = Bool()
  val is_ecall     = Bool()
  val is_mret      = Bool()
}

class IDU extends Module {
  val io = IO(new Bundle {
    val in  = Flipped(Decoupled(new IfuOut))
    val out = Decoupled(new IduOut)
    val gpr = Flipped(new gprReadIO)
    val csr = Flipped(new csrReadIO)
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

  val isEcall = Instructions.ECALL === io.in.bits.inst
  val isMret  = Instructions.MRET === io.in.bits.inst

  val csrAddr = MuxCase(io.in.bits.inst(31, 20), Seq(
    isEcall -> csrNumber.mtvec,
    isMret  -> csrNumber.mepc
  ))

  io.csr.raddr1 := csrAddr

  io.out.bits.csr_addr  := csrAddr
  io.out.bits.csr_rdata := io.csr.rdata1
  io.out.bits.is_ecall  := isEcall
  io.out.bits.is_mret   := isMret
  io.out.bits.rd_idx    := io.in.bits.inst(11, 7)
  io.out.bits.is_ebreak := (io.in.bits.inst === "b00000000000100000000000001110011".U)

  io.in.ready  := io.out.ready
  io.out.valid := io.in.valid
}
