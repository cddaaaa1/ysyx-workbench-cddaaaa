package npc

import chisel3._
import chisel3.util.{Cat, Decoupled, MuxLookup}
import npc.ControlCodes._

class ExuOut extends Bundle{
  val ctrl_signals    = new Bundle {
    val lsu = new LSUCtrlSignals
    val wbu = new WBUCtrlSignals
  }
  val alu_result      = Output(UInt(32.W))
  val redirect        = Output(Bool())
  val redirect_target = Output(UInt(32.W))
  val rd2             = Output(UInt(32.W))
  val csr_rdata       = Output(UInt(32.W))
  val rd_idx          = Output(UInt(5.W))
  val csr_addr        = Output(UInt(12.W))
  val pc              = Output(UInt(32.W))
  val inst            = Output(UInt(32.W))
  val is_ebreak       = Output(Bool())
}

class EXU extends Module {
  val io = IO(new Bundle{
    val in  = Flipped(Decoupled(new IduOut))
    val out = Decoupled(new ExuOut)
  })

  val alu = Module(new ALU)

  val alu_src1 = MuxLookup(io.in.bits.ctrl_signals.exu.alu_src1, io.in.bits.rd1)(Seq(
    Src1Pc  -> io.in.bits.pc,
    Src1Rs1 -> io.in.bits.rd1
  ))

  val alu_src2 = MuxLookup(io.in.bits.ctrl_signals.exu.alu_src2, io.in.bits.rd2)(Seq(
    Src2Imm -> io.in.bits.imm_ext,
    Src2Rs2 -> io.in.bits.rd2,
    Src2Csr -> io.in.bits.csr_rdata
  ))

  alu.io.a      := alu_src1
  alu.io.b      := alu_src2
  alu.io.alu_op := io.in.bits.ctrl_signals.exu.alu_op

  io.out.bits.ctrl_signals.lsu := io.in.bits.ctrl_signals.lsu
  io.out.bits.ctrl_signals.wbu := io.in.bits.ctrl_signals.wbu
  io.out.bits.alu_result       := alu.io.result
  io.out.bits.rd2              := io.in.bits.rd2
  io.out.bits.csr_rdata        := io.in.bits.csr_rdata
  io.out.bits.rd_idx           := io.in.bits.rd_idx
  io.out.bits.csr_addr         := io.in.bits.csr_addr
  io.out.bits.pc               := io.in.bits.pc
  io.out.bits.inst             := io.in.bits.inst
  io.out.bits.is_ebreak        := io.in.bits.is_ebreak

  val jump_op     = io.in.bits.ctrl_signals.exu.jump_op
  val isJal       = jump_op === JumpJal
  val isJalr      = jump_op === JumpJalr
  val isBranch    = jump_op === JumpBranch
  val branchTaken = isBranch && alu.io.cmp_result

  val rt_src1 = MuxLookup(jump_op, io.in.bits.rd1)(Seq(
    JumpJal    -> io.in.bits.pc,
    JumpBranch -> io.in.bits.pc,
    JumpJalr   -> io.in.bits.rd1
  ))

  val rt_sum = rt_src1 + io.in.bits.imm_ext

  io.out.bits.redirect        := isJal || isJalr || branchTaken
  io.out.bits.redirect_target := MuxLookup(jump_op, rt_sum)(Seq(
    JumpJalr   -> Cat(rt_sum(31, 1), 0.U(1.W)),
    JumpBranch -> rt_sum,
    JumpJal    -> rt_sum
  ))

  io.in.ready  := io.out.ready
  io.out.valid := io.in.valid
}
