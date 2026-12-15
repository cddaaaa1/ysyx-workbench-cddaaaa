TEST ?= prog_sb
CROSS_COMPILE ?= riscv64-linux-gnu-
MAXCYCLE ?= 1000
IMAGE := build/$(TEST)
VCD ?= $(abspath $(IMAGE).vcd)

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

run: image
	@$(MAKE) -s -C "$(NPC_HOME)" sim-run ARCH=riscv32e-npc \
		IMG="$(abspath $(IMAGE).bin)" MAXCYCLE=$(MAXCYCLE) VCD="$(VCD)"

wave:
	@$(MAKE) run WAVE=1
