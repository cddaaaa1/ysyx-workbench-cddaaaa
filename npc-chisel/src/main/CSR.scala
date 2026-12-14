package npc

import chisel3._
import chisel3.util.{Cat, is, switch}

object csrNumber {
  val mvendorid = "hF11".U(12.W)
  val marchid   = "hF12".U(12.W)
  val mcycle    = "hB00".U(12.W)
  val mcycleh   = "hB80".U(12.W)
  val mcause    = "h342".U(12.W)
  val mstatus   = "h300".U(12.W)
  val mepc      = "h341".U(12.W)
  val mtvec     = "h305".U(12.W)
}

class csrReadIO extends Bundle{
  val raddr1 = Input(UInt(12.W))
  val rdata1 = Output(UInt(32.W))
}

class csrWriteIO extends Bundle{
  val waddr = Input(UInt(12.W))
  val wdata = Input(UInt(32.W))
  val wen   = Input(Bool())
}

class csrTrapIO extends Bundle{
  val en    = Input(Bool()) 
  val pc    = Input(UInt(32.W))
  val code  = Input(UInt(32.W))
}

class csrIO extends Bundle{
  val read  = new csrReadIO()
  val write = new csrWriteIO()
  val trap  = new csrTrapIO()
}

class CSR extends Module {
  val io = IO(new csrIO)

  val mcycle    = RegInit(0.U(64.W))
  val mvendorid = RegInit("h79737978".U(32.W))
  val marchid   = RegInit(26100296.U(32.W))
  val mcause    = RegInit(0.U(32.W))
  val mstatus   = RegInit(0.U(32.W))
  val mepc      = RegInit(0.U(32.W))
  val mtvec     = RegInit(0.U(32.W))

  mcycle := mcycle + 1.U

  when(io.write.wen) {
    switch(io.write.waddr) {
      is(csrNumber.mcycle)  { mcycle := Cat(mcycle(63, 32), io.write.wdata) }
      is(csrNumber.mcycleh) { mcycle := Cat(io.write.wdata, mcycle(31, 0)) }
      is(csrNumber.mcause)  { mcause := io.write.wdata}
      is(csrNumber.mstatus) { mstatus:= io.write.wdata}
      is(csrNumber.mepc)    { mepc   := io.write.wdata}
      is(csrNumber.mtvec)   { mtvec  := io.write.wdata}
    }
  }

  io.read.rdata1 := 0.U
  switch(io.read.raddr1) {
    is(csrNumber.mvendorid) { io.read.rdata1 := mvendorid     } 
    is(csrNumber.marchid)   { io.read.rdata1 := marchid       }
    is(csrNumber.mcycle)    { io.read.rdata1 := mcycle(31, 0) }
    is(csrNumber.mcycleh)   { io.read.rdata1 := mcycle(63, 32)}
    is(csrNumber.mcause)    { io.read.rdata1 := mcause        }
    is(csrNumber.mstatus)   { io.read.rdata1 := mstatus       }     
    is(csrNumber.mepc)      { io.read.rdata1 := mepc          }
    is(csrNumber.mtvec)     { io.read.rdata1 := mtvec         }   
  }

  when(io.trap.en) {
    mepc   := io.trap.pc
    mcause := io.trap.code
  }.elsewhen(io.write.wen) {
    switch(io.write.waddr) {
      is(csrNumber.mcycle)  { mcycle := Cat(mcycle(63, 32), io.write.wdata) }
      is(csrNumber.mcycleh) { mcycle := Cat(io.write.wdata, mcycle(31, 0)) }
      is(csrNumber.mcause)  { mcause := io.write.wdata}
      is(csrNumber.mstatus) { mstatus:= io.write.wdata}
      is(csrNumber.mepc)    { mepc   := io.write.wdata}
      is(csrNumber.mtvec)   { mtvec  := io.write.wdata}
    }
  }

}
