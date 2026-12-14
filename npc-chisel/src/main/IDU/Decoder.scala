package npc

import chisel3._
import chisel3.util.{BitPat, ListLookup}

object Instructions {
  def ADD   = BitPat("b0000000??????????000?????0110011")
  def SUB   = BitPat("b0100000??????????000?????0110011")
  def SLL   = BitPat("b0000000??????????001?????0110011")
  def SLT   = BitPat("b0000000??????????010?????0110011")
  def SLTU  = BitPat("b0000000??????????011?????0110011")
  def XOR   = BitPat("b0000000??????????100?????0110011")
  def SRL   = BitPat("b0000000??????????101?????0110011")
  def SRA   = BitPat("b0100000??????????101?????0110011")
  def OR    = BitPat("b0000000??????????110?????0110011")
  def AND   = BitPat("b0000000??????????111?????0110011")

  def ADDI  = BitPat("b?????????????????000?????0010011")
  def SLLI  = BitPat("b0000000??????????001?????0010011")
  def SLTI  = BitPat("b?????????????????010?????0010011")
  def SLTIU = BitPat("b?????????????????011?????0010011")
  def XORI  = BitPat("b?????????????????100?????0010011")
  def SRLI  = BitPat("b0000000??????????101?????0010011")
  def SRAI  = BitPat("b0100000??????????101?????0010011")
  def ORI   = BitPat("b?????????????????110?????0010011")
  def ANDI  = BitPat("b?????????????????111?????0010011")

  def LUI   = BitPat("b?????????????????????????0110111")
  def AUIPC = BitPat("b?????????????????????????0010111")
  def JAL   = BitPat("b?????????????????????????1101111")
  def JALR  = BitPat("b?????????????????000?????1100111")

  def BEQ   = BitPat("b?????????????????000?????1100011")
  def BNE   = BitPat("b?????????????????001?????1100011")
  def BLT   = BitPat("b?????????????????100?????1100011")
  def BGE   = BitPat("b?????????????????101?????1100011")
  def BLTU  = BitPat("b?????????????????110?????1100011")
  def BGEU  = BitPat("b?????????????????111?????1100011")

  def LB   = BitPat("b?????????????????000?????0000011")
  def LH   = BitPat("b?????????????????001?????0000011")
  def LW   = BitPat("b?????????????????010?????0000011")
  def LBU  = BitPat("b?????????????????100?????0000011")
  def LHU  = BitPat("b?????????????????101?????0000011")
  def SB   = BitPat("b?????????????????000?????0100011")
  def SH   = BitPat("b?????????????????001?????0100011")
  def SW   = BitPat("b?????????????????010?????0100011")

  def CSRRS = BitPat("b?????????????????010?????1110011")
  def CSRRW = BitPat("b?????????????????001?????1110011")

  def ECALL = BitPat("b00000000000000000000000001110011")
  def MRET  = BitPat("b00110000001000000000000001110011")
}

class IDUCtrlSignals extends Bundle {
  val imm_type = Output(UInt(3.W))
}

class EXUCtrlSignals extends Bundle {
  val alu_op   = Output(UInt(4.W))
  val jump_op  = Output(UInt(4.W))
  val alu_src1 = Output(UInt(1.W))
  val alu_src2 = Output(UInt(2.W))
}

class LSUCtrlSignals extends Bundle {
  val lsu_op = Output(UInt(4.W))
}

class WBUCtrlSignals extends Bundle {
  val wb_sel = Output(UInt(2.W))
  val gpr_we = Output(Bool())
  val csr_we = Output(Bool())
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
  val AluPassA = 15.U(4.W)

  val ImmNone = 0.U(3.W)
  val ImmI    = 1.U(3.W)
  val ImmS    = 2.U(3.W)
  val ImmB    = 3.U(3.W)
  val ImmU    = 4.U(3.W)
  val ImmJ    = 5.U(3.W)

  val NoJump     = 0.U(4.W)
  val JumpJal    = 1.U(4.W)
  val JumpJalr   = 2.U(4.W)
  val JumpBranch = 3.U(4.W)

  val Src1Rs1 = 0.U(1.W)
  val Src1Pc  = 1.U(1.W)
  val Src2Rs2 = 0.U(2.W)
  val Src2Imm = 1.U(2.W)
  val Src2Csr = 2.U(2.W)

  val LsuNone = 0.U(4.W)
  val LsuLb   = 1.U(4.W)
  val LsuLh   = 2.U(4.W)
  val LsuLw   = 3.U(4.W)
  val LsuLbu  = 4.U(4.W)
  val LsuLhu  = 5.U(4.W)
  val LsuSb   = 6.U(4.W)
  val LsuSh   = 7.U(4.W)
  val LsuSw   = 8.U(4.W)

  val WbAlu = 0.U(2.W)
  val WbMem = 1.U(2.W)
  val WbPc4 = 2.U(2.W)
  val WbCsr = 3.U(2.W)
}

object DECODER {
  import npc.ControlCodes._
  import Instructions._

  // Format:     imm_type alu_op    jump_op   alu_src1 alu_src2 lsu_op   wb_sel gpr_we  csr_we
  private val default =
           List(ImmNone, AluAdd,   NoJump,   Src1Rs1, Src2Rs2, LsuNone, WbAlu, false.B, false.B)

  private val readOnlyCsr = List(ImmNone, AluOr, NoJump, Src1Rs1, Src2Csr, LsuNone, WbCsr, true.B, false.B)

  private val map = Array(
    ADD   -> List(ImmNone, AluAdd,  NoJump, Src1Rs1, Src2Rs2, LsuNone, WbAlu, true.B, false.B),
    SUB   -> List(ImmNone, AluSub,  NoJump, Src1Rs1, Src2Rs2, LsuNone, WbAlu, true.B, false.B),
    SLL   -> List(ImmNone, AluSll,  NoJump, Src1Rs1, Src2Rs2, LsuNone, WbAlu, true.B, false.B),
    SLT   -> List(ImmNone, AluSlt,  NoJump, Src1Rs1, Src2Rs2, LsuNone, WbAlu, true.B, false.B),
    SLTU  -> List(ImmNone, AluSltu, NoJump, Src1Rs1, Src2Rs2, LsuNone, WbAlu, true.B, false.B),
    XOR   -> List(ImmNone, AluXor,  NoJump, Src1Rs1, Src2Rs2, LsuNone, WbAlu, true.B, false.B),
    SRL   -> List(ImmNone, AluSrl,  NoJump, Src1Rs1, Src2Rs2, LsuNone, WbAlu, true.B, false.B),
    SRA   -> List(ImmNone, AluSra,  NoJump, Src1Rs1, Src2Rs2, LsuNone, WbAlu, true.B, false.B),
    OR    -> List(ImmNone, AluOr,   NoJump, Src1Rs1, Src2Rs2, LsuNone, WbAlu, true.B, false.B),
    AND   -> List(ImmNone, AluAnd,  NoJump, Src1Rs1, Src2Rs2, LsuNone, WbAlu, true.B, false.B),

    ADDI  -> List(ImmI, AluAdd,  NoJump, Src1Rs1, Src2Imm, LsuNone, WbAlu, true.B, false.B),
    SLLI  -> List(ImmI, AluSll,  NoJump, Src1Rs1, Src2Imm, LsuNone, WbAlu, true.B, false.B),
    SLTI  -> List(ImmI, AluSlt,  NoJump, Src1Rs1, Src2Imm, LsuNone, WbAlu, true.B, false.B),
    SLTIU -> List(ImmI, AluSltu, NoJump, Src1Rs1, Src2Imm, LsuNone, WbAlu, true.B, false.B),
    XORI  -> List(ImmI, AluXor,  NoJump, Src1Rs1, Src2Imm, LsuNone, WbAlu, true.B, false.B),
    SRLI  -> List(ImmI, AluSrl,  NoJump, Src1Rs1, Src2Imm, LsuNone, WbAlu, true.B, false.B),
    SRAI  -> List(ImmI, AluSra,  NoJump, Src1Rs1, Src2Imm, LsuNone, WbAlu, true.B, false.B),
    ORI   -> List(ImmI, AluOr,   NoJump, Src1Rs1, Src2Imm, LsuNone, WbAlu, true.B, false.B),
    ANDI  -> List(ImmI, AluAnd,  NoJump, Src1Rs1, Src2Imm, LsuNone, WbAlu, true.B, false.B),

    LUI   -> List(ImmU, AluPassB, NoJump,   Src1Rs1, Src2Imm, LsuNone, WbAlu, true.B, false.B),
    AUIPC -> List(ImmU, AluAdd,   NoJump,   Src1Pc,  Src2Imm, LsuNone, WbAlu, true.B, false.B),
    JAL   -> List(ImmJ, AluAdd,   JumpJal,  Src1Pc,  Src2Imm, LsuNone, WbPc4, true.B, false.B),
    JALR  -> List(ImmI, AluAdd,   JumpJalr, Src1Rs1, Src2Imm, LsuNone, WbPc4, true.B, false.B),

    BEQ   -> List(ImmB, AluEq,   JumpBranch, Src1Rs1, Src2Rs2, LsuNone, WbAlu, false.B, false.B),
    BNE   -> List(ImmB, AluNe,   JumpBranch, Src1Rs1, Src2Rs2, LsuNone, WbAlu, false.B, false.B),
    BLT   -> List(ImmB, AluSlt,  JumpBranch, Src1Rs1, Src2Rs2, LsuNone, WbAlu, false.B, false.B),
    BGE   -> List(ImmB, AluGe,   JumpBranch, Src1Rs1, Src2Rs2, LsuNone, WbAlu, false.B, false.B),
    BLTU  -> List(ImmB, AluSltu, JumpBranch, Src1Rs1, Src2Rs2, LsuNone, WbAlu, false.B, false.B),
    BGEU  -> List(ImmB, AluGeu,  JumpBranch, Src1Rs1, Src2Rs2, LsuNone, WbAlu, false.B, false.B),

    LB   -> List(ImmI, AluAdd, NoJump, Src1Rs1, Src2Imm, LsuLb,  WbMem, true.B, false.B),
    LH   -> List(ImmI, AluAdd, NoJump, Src1Rs1, Src2Imm, LsuLh,  WbMem, true.B, false.B),
    LW   -> List(ImmI, AluAdd, NoJump, Src1Rs1, Src2Imm, LsuLw,  WbMem, true.B, false.B),
    LBU  -> List(ImmI, AluAdd, NoJump, Src1Rs1, Src2Imm, LsuLbu, WbMem, true.B, false.B),
    LHU  -> List(ImmI, AluAdd, NoJump, Src1Rs1, Src2Imm, LsuLhu, WbMem, true.B, false.B),
    SB   -> List(ImmS, AluAdd, NoJump, Src1Rs1, Src2Imm, LsuSb,  WbAlu, false.B, false.B),
    SH   -> List(ImmS, AluAdd, NoJump, Src1Rs1, Src2Imm, LsuSh,  WbAlu, false.B, false.B),
    SW   -> List(ImmS, AluAdd, NoJump, Src1Rs1, Src2Imm, LsuSw,  WbAlu, false.B, false.B),

    CSRRS -> List(ImmNone, AluOr   , NoJump, Src1Rs1, Src2Csr, LsuNone, WbCsr, true.B, true.B),
    CSRRW -> List(ImmNone, AluPassA, NoJump, Src1Rs1, Src2Rs2, LsuNone, WbCsr, true.B, true.B),

    ECALL -> List(ImmNone, AluAdd  , NoJump, Src1Rs1, Src2Rs2, LsuNone, WbCsr, false.B, false.B),
    MRET  -> List(ImmNone, AluAdd  , NoJump, Src1Rs1, Src2Rs2, LsuNone, WbCsr, false.B, false.B)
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
  io.signals.lsu.lsu_op   := controlSignals(5)
  io.signals.wbu.wb_sel   := controlSignals(6)
  io.signals.wbu.gpr_we   := controlSignals(7).asBool
  io.signals.wbu.csr_we   := controlSignals(8).asBool
}
