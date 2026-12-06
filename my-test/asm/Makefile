TEST ?= prog_sb
CROSS_COMPILE ?= riscv64-linux-gnu-
MAXCYCLE ?= 128
IMAGE := build/$(TEST)

.PHONY: image run wave
.DELETE_ON_ERROR:

image: $(IMAGE).bin $(IMAGE).dump

build:
	mkdir -p $@

$(IMAGE).o: tests/$(TEST).s Makefile | build
	$(CROSS_COMPILE)as -march=rv32e -mabi=ilp32e -o $@ $<

$(IMAGE).elf: $(IMAGE).o
	$(CROSS_COMPILE)ld -m elf32lriscv --no-relax -Ttext=0x80000000 -e _start -o $@ $<

$(IMAGE).bin: $(IMAGE).elf
	$(CROSS_COMPILE)objcopy -O binary $< $@

$(IMAGE).dump: $(IMAGE).elf
	$(CROSS_COMPILE)objdump -d -M no-aliases $< > $@

run: NPC_TARGET = sim-run
wave: NPC_TARGET = sim-wave
run wave: image
	$(MAKE) -C ../../npc-chisel $(NPC_TARGET) ARCH=riscv32e-npc BATCH=1 \
		MAXCYCLE=$(MAXCYCLE) IMG="$(abspath $(IMAGE).bin)"
