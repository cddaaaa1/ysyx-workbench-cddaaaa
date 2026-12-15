    .option arch, +zicsr
    .text
    .globl _start
_start:
    la   t0, trap_entry
    csrw mtvec, t0
    li   a0, 1              # Fail if ecall falls through.

ecall_site:
    ecall
    ebreak

    .balign 4
trap_entry:
    # check mecp
    csrr t0, mepc
    la   t1, ecall_site
    bne  t0, t1, fail

    # mepc = mepc + 4
    addi t0, t0, 4          
    csrw mepc, t0       

    # check mcause    
    csrr t0, mcause
    li   t1, 11    
    bne  t0, t1, fail
    li   a0, 0
    mret

fail:
    li   a0, 1
    ebreak
