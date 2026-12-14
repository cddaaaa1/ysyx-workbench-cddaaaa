  .option arch, +zicsr
  .text
  .globl _start
_start:
  la t0, trap_entry
  csrw mtvec, t0    # set handler entry
  li a0, 1

ecall_site:
  ecall
fail:
  ebreak

  .balign 4
trap_entry:
  csrr t0, mcause   # read mcause
  li t1, 11 
  bne t0, t1, fail  # verify macause == 11
  csrr t0, mepc     # read mepc
  la t1, ecall_site 
  bne t0, t1, fail  # verify mepc == ecall_site
  li a0, 0          
  ebreak
