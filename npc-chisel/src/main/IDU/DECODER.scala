package npc

import chisel3._
import chisel3.util.{BitPat, ListLookup}

object Instructions {
  def ADD  =  BitPat("b0000000??????????000?????0110011")
  def ADDI =  BitPat("b?????????????????000?????0010011")
  def LUI  =  BitPat("b?????????????????????????0110111")
  def JALR =  BitPat("b?????????????????000?????1100111")
  def LW   =  BitPat("b?????????????????010?????0000011")
  def LBU  =  BitPat("b?????????????????100?????0000011")
  def SW   =  BitPat("b?????????????????010?????0100011")
  def SB   =  BitPat("b?????????????????000?????0100011")
}

class IDUCtrlSignals extends Bundle {
  val imm_type = Output(UInt(3.W))
}

class EXUCtrlSignals extends Bundle {
  val alu_op   = Output(UInt(4.W))
  val jump_op  = Output(UInt(4.W))
  val alu_src1 = Output(UInt(1.W))
  val alu_src2 = Output(UInt(1.W))
}

class LSUCtrlSignals extends Bundle {
  val lsu_op = Output(UInt(4.W))
}

class WBUCtrlSignals extends Bundle {
  val wb_sel = Output(UInt(2.W))
  val gpr_we = Output(Bool())
}

class CtrlSignals extends Bundle {
  val idu = new IDUCtrlSignals
  val exu = new EXUCtrlSignals
  val lsu = new LSUCtrlSignals
  val wbu = new WBUCtrlSignals
}

object ControlCodes {
  val AluAdd   = 0.U(4.W)
  val AluSub   = 1.U(4.W)
  val AluOr    = 2.U(4.W)
  val AluPassB = 3.U(4.W)
  val AluEq    = 4.U(4.W)
  val AluSll   = 5.U(4.W)
  val AluSrl   = 6.U(4.W)
  val AluSra   = 7.U(4.W)
  val AluAnd   = 8.U(4.W)
  val AluXor   = 9.U(4.W)
  val AluSlt   = 10.U(4.W)
  val AluSltu  = 11.U(4.W)
  val AluNe    = 12.U(4.W)
  val AluGe    = 13.U(4.W)
  val AluGeu   = 14.U(4.W)

  val ImmNone = 0.U(3.W)
  val ImmI    = 1.U(3.W)
  val ImmS    = 2.U(3.W)
  val ImmB    = 3.U(3.W)
  val ImmU    = 4.U(3.W)
  val ImmJ    = 5.U(3.W)

  val NoJump   = 0.U(4.W)
  val JumpJalr = 2.U(4.W)

  val Src1Rs1 = 0.U(1.W)
  val Src2Rs2 = 0.U(1.W)
  val Src2Imm = 1.U(1.W)

  val LsuNone = 0.U(4.W)
  val LsuLw   = 3.U(4.W)
  val LsuLbu  = 4.U(4.W)
  val LsuSb   = 6.U(4.W)
  val LsuSw   = 8.U(4.W)

  val WbAlu = 0.U(2.W)
  val WbMem = 1.U(2.W)
  val WbPc4 = 2.U(2.W)
}

object DECODER {
  import npc.ControlCodes._
  import Instructions._

  // Format:     imm_type alu_op    jump_op   alu_src1 alu_src2 lsu_op   wb_sel gpr_we
  private val default =
           List(ImmNone, AluAdd,   NoJump,   Src1Rs1, Src2Rs2, LsuNone, WbAlu, false.B)

  private val map = Array(
    ADD  -> List(ImmNone, AluAdd,   NoJump,   Src1Rs1, Src2Rs2, LsuNone, WbAlu, true.B),
    ADDI -> List(ImmI,    AluAdd,   NoJump,   Src1Rs1, Src2Imm, LsuNone, WbAlu, true.B),
    LUI  -> List(ImmU,    AluPassB, NoJump,   Src1Rs1, Src2Imm, LsuNone, WbAlu, true.B),
    JALR -> List(ImmI,    AluAdd,   JumpJalr, Src1Rs1, Src2Imm, LsuNone, WbPc4, true.B),
    LW   -> List(ImmI,    AluAdd,   NoJump,   Src1Rs1, Src2Imm, LsuLw,   WbMem, true.B),
    LBU  -> List(ImmI,    AluAdd,   NoJump,   Src1Rs1, Src2Imm, LsuLbu,  WbMem, true.B),
    SW   -> List(ImmS,    AluAdd,   NoJump,   Src1Rs1, Src2Imm, LsuSw,   WbAlu, false.B),
    SB   -> List(ImmS,    AluAdd,   NoJump,   Src1Rs1, Src2Imm, LsuSb,   WbAlu, false.B)
  )
}

class DECODER extends Module {
  val io = IO(new Bundle {
    val inst    = Input(UInt(32.W))
    val signals = new CtrlSignals
  })

  val controlSignals = ListLookup(io.inst, DECODER.default, DECODER.map)

  io.signals.idu.imm_type := controlSignals(0)
  io.signals.exu.alu_op   := controlSignals(1)
  io.signals.exu.jump_op  := controlSignals(2)
  io.signals.exu.alu_src1 := controlSignals(3)
  io.signals.exu.alu_src2 := controlSignals(4)
  io.signals.lsu.lsu_op  := controlSignals(5)
  io.signals.wbu.wb_sel  := controlSignals(6)
  io.signals.wbu.gpr_we  := controlSignals(7).asBool
}
