package npc

import chisel3._

sealed abstract class Platform(val resetPc: Long) {
  def isSkipRef(addr: UInt, isLoad: Bool, isStore: Bool): Bool 
}

object Platform {
  case object Npc extends Platform(0x80000000L) {
    private def isMmio(addr: UInt, isLoad: Bool, isStore: Bool): Bool =
      (isLoad && (addr === "h2000_0000".U || addr === "h2000_0004".U)) ||
      (isStore && addr === "h1000_0000".U)

    def isSkipRef(addr: UInt, isLoad: Bool, isStore: Bool): Bool =  isMmio(addr, isLoad, isStore)
  }

  case object YsyxSoC extends Platform(0x30000000L) {
    private def isMmio(addr: UInt, isLoad: Bool, isStore: Bool): Bool =
      (isLoad || isStore) && addr >= "h1000_0000".U && addr < "h1000_1000".U

    // private def isMrom(addr: UInt): Bool =
    //   addr >= "h2000_0000".U && addr < "h2000_1000".U

    // private def isSram(addr: UInt): Bool =
    //   addr >= "h0f00_0000".U && addr < "h0f00_2000".U

    def isSkipRef(addr: UInt, isLoad: Bool, isStore: Bool): Bool = isMmio(addr, isLoad, isStore)
    
  }

  def fromArch(arch: String): Platform = arch match {
    case "minirv-npc" | "riscv32e-npc"         => Npc
    case "minirv-ysyxsoc" | "riscv32e-ysyxsoc" => YsyxSoC
    case _ => throw new IllegalArgumentException(s"Unsupported ARCH: $arch")
  }
}
