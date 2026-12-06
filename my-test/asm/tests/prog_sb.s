    .text
    .globl _start
_start:
    lla  a1, sample
    li   a2, 0xab
probe:
    sb   a2, 1(a1)
    lw   a3, 0(a1)
    li   t0, 0x1234ab78
    bne  a3, t0, fail
    li   a0, 0
    ebreak
fail:
    li   a0, 1
    ebreak

    .balign 4
sample:
    .word 0x12345678
