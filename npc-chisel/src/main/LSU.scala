package npc

import chisel3._
import chisel3.util._
import npc.ControlCodes._

class LsuOut extends Bundle {
  val ctrl_signals = new Bundle {
    val wbu = new WBUCtrlSignals
  }
  val alu_result   = Output(UInt(32.W))
  val mem_rdata    = Output(UInt(32.W))
  val csr_rdata    = Output(UInt(32.W))
  val rd_idx       = Output(UInt(5.W))
  val csr_addr     = Output(UInt(12.W))
  val pc           = Output(UInt(32.W))
  val inst         = Output(UInt(32.W))
  val is_ebreak    = Output(Bool())
  val is_ecall     = Output(Bool())
  val is_mret      = Output(Bool())
  val is_mmio      = Output(Bool())
}

class LSU extends Module {
  val io = IO(new Bundle {
    val in  = Flipped(Decoupled(new ExuOut))
    val out = Decoupled(new LsuOut)
    val dmem = new AXI4Master
  })

  val byteOffset = io.in.bits.alu_result(1, 0)
  val halfOffset = byteOffset(1)
  val byteShift  = Cat(byteOffset, 0.U(3.W))
  val halfShift  = Cat(halfOffset, 0.U(4.W))

  val byteSize = 0.U(2.W)
  val halfSize = 1.U(2.W)
  val wordSize = 2.U(2.W)

  val size       = WireDefault(byteSize)
  val wdata      = WireDefault(0.U(32.W))
  val wmask      = WireDefault(0.U(4.W))
  val isLoad     = WireDefault(false.B)
  val isStore    = WireDefault(false.B)
  val signExtend = WireDefault(false.B)

  val readByte     = (io.dmem.rdata >> byteShift)(7, 0)
  val readHalf     = (io.dmem.rdata >> halfShift)(15, 0)
  val extendedByte = Cat(Fill(24, signExtend && readByte(7)), readByte)
  val extendedHalf = Cat(Fill(16, signExtend && readHalf(15)), readHalf)
  val rdata        = MuxLookup(size, extendedByte)(Seq(
    byteSize -> extendedByte,
    halfSize -> extendedHalf,
    wordSize -> io.dmem.rdata
  ))

  switch(io.in.bits.ctrl_signals.lsu.lsu_op) {
    is(LsuSb) {
      size    := byteSize
      isStore := true.B
      wdata   := (io.in.bits.rd2 << byteShift)(31, 0)
      wmask   := (1.U(4.W) << byteOffset)(3, 0)
    }
    is(LsuSh) {
      size    := halfSize
      isStore := true.B
      wdata   := (io.in.bits.rd2 << halfShift)(31, 0)
      wmask   := ("b0011".U(4.W) << Cat(halfOffset, 0.U(1.W)))(3, 0)
    }
    is(LsuSw) {
      size    := wordSize
      isStore := true.B
      wdata   := io.in.bits.rd2
      wmask   := "b1111".U
    }
    is(LsuLbu) {
      size   := byteSize
      isLoad := true.B
    }
    is(LsuLb) {
      size       := byteSize
      isLoad     := true.B
      signExtend := true.B
    }
    is(LsuLhu) {
      size   := halfSize
      isLoad := true.B
    }
    is(LsuLh) {
      size       := halfSize
      isLoad     := true.B
      signExtend := true.B
    }
    is(LsuLw) {
      size   := wordSize
      isLoad := true.B
    }
  }
  
  val s_req :: s_wait_resp :: Nil = Enum(2)
  val read_state  = RegInit(s_req)
  val write_state = RegInit(s_req)

  val arFire = io.dmem.arvalid && io.dmem.arready
  val rFire  = io.dmem.rvalid && io.dmem.rready

  read_state := MuxLookup(read_state, s_req)(Seq(
    s_req       -> Mux(arFire, s_wait_resp, s_req),
    s_wait_resp -> Mux(rFire , s_req, s_wait_resp)
  ))

  val reqEnabled  = RegInit(false.B)
  reqEnabled     := true.B 

  io.dmem.setMasterDefaults()
  io.dmem.araddr  := io.in.bits.alu_result
  io.dmem.arvalid := read_state === s_req && io.in.valid && isLoad && !reset.asBool && reqEnabled
  io.dmem.rready  := read_state === s_wait_resp && io.out.ready && !reset.asBool
  
  val awSent = RegInit(false.B)
  val wSent  = RegInit(false.B)
  val awFire = io.dmem.awvalid && io.dmem.awready
  val wFire  = io.dmem.wvalid && io.dmem.wready
  val bFire  = io.dmem.bvalid && io.dmem.bready
  val writeReqDone = (awSent || awFire) && (wSent || wFire)

  write_state := MuxLookup(write_state, s_req)(Seq(
    s_req       -> Mux(writeReqDone, s_wait_resp, s_req),
    s_wait_resp -> Mux(bFire, s_req, s_wait_resp)
  ))

  awSent := Mux(bFire, false.B, awSent || awFire)
  wSent  := Mux(bFire, false.B, wSent  || wFire)

  val writeReq = write_state === s_req && io.in.valid && isStore && !reset.asBool
  io.dmem.awaddr  := io.in.bits.alu_result
  io.dmem.awvalid := writeReq && !awSent && reqEnabled
  io.dmem.wdata   := wdata
  io.dmem.wstrb   := wmask
  io.dmem.wvalid  := writeReq && !wSent && reqEnabled
  io.dmem.bready  := write_state === s_wait_resp && io.out.ready && !reset.asBool

  val resultValid = MuxCase(read_state === s_req && write_state === s_req, Seq(
    isLoad  -> (read_state === s_wait_resp && io.dmem.rvalid),
    isStore -> (write_state === s_wait_resp && io.dmem.bvalid)
  ))
  io.in.ready  := !reset.asBool && io.out.ready && resultValid
  io.out.valid := !reset.asBool && io.in.valid && resultValid

  io.out.bits.ctrl_signals.wbu := io.in.bits.ctrl_signals.wbu
  io.out.bits.alu_result       := io.in.bits.alu_result
  io.out.bits.mem_rdata        := Mux(isLoad, rdata, 0.U)
  io.out.bits.csr_rdata        := io.in.bits.csr_rdata
  io.out.bits.rd_idx           := io.in.bits.rd_idx
  io.out.bits.csr_addr         := io.in.bits.csr_addr
  io.out.bits.pc               := io.in.bits.pc
  io.out.bits.inst             := io.in.bits.inst
  io.out.bits.is_ebreak        := io.in.bits.is_ebreak
  io.out.bits.is_ecall         := io.in.bits.is_ecall
  io.out.bits.is_mret          := io.in.bits.is_mret
  io.out.bits.is_mmio          := (isLoad  && io.dmem.araddr === "h2000_0000".U) ||
                                  (isLoad  && io.dmem.araddr === "h2000_0004".U) ||
                                  (isStore && io.dmem.awaddr === "h1000_0000".U)
}
