.DEFAULT_GOAL := default

VERILATOR := verilator
SIM  ?= verilator
ARCH ?= minirv-npc

NPC_HOME := $(CURDIR)
SOC_HOME ?= $(abspath $(NPC_HOME)/../ysyxSoC)

-include $(NPC_HOME)/config.mk

ifneq ($(filter $(ARCH),minirv-npc riscv32e-npc),)
	TOPNAME := TOP
else ifneq ($(filter $(ARCH),minirv-ysyxsoc riscv32e-ysyxsoc),)
	TOPNAME   := ysyxSoCFull
	PERIP_DIR := $(SOC_HOME)/perip
	CDEFINES  := -DCONFIG_YSYXSOC
	SOC_VSRCS := $(sort $(shell find "$(PERIP_DIR)" -type f \( -name '*.v' -o -name '*.sv' \))) $(SOC_HOME)/build/ysyxSoCFull.v
	INC_FLAGS := -I$(PERIP_DIR)/spi/rtl -I$(PERIP_DIR)/uart16550/rtl
else
	$(error "$(ARCH)" not available)
endif

SIM_VSRC = $(NPC_VSRCS) $(SOC_VSRCS)

ifneq ($(SIM),verilator)
$(error SIM must be verilator; got "$(SIM)")
endif

IMG ?= $(abspath $(NPC_HOME)/../am-kernels/tests/cpu-tests/build/dummy-minirv-npc.bin)
VCD ?= dump.vcd
SIM_BIN := $(NPC_HOME)/build/sim/sim-$(TOPNAME)
CSRC_DIR := $(NPC_HOME)/csrc
PERIP_DIR    := $(NPC_HOME)/../ysyxSoC/perip

SIM_CSRC := $(wildcard $(CSRC_DIR)/*.cpp) $(wildcard $(CSRC_DIR)/monitor/*.cpp) $(wildcard $(CSRC_DIR)/monitor/sdb/*.cpp)
SIM_CSRC += $(CSRC_DIR)/monitor/sdb/watchpoint.c
HDRS := $(wildcard $(CSRC_DIR)/include/*.h $(CSRC_DIR)/monitor/*.h $(CSRC_DIR)/monitor/sdb/*.h)
LDFLAGS += -lreadline
NPC_ARGS ?= $(if $(filter 1,$(BATCH)),-b) --log=$(NPC_HOME)/build/sim/npc-log.txt

VERILATOR_CFLAGS  := -MMD -O3 --x-assign fast --x-initial fast --noassert --trace
VERILATOR_CFLAGS  += --build -j $(shell nproc) -cc --exe --top-module $(TOPNAME) --l2-name top
VERILATOR_CFLAGS  += --timescale 1ns/1ns --no-timing -Wno-fatal --autoflush
VERILATOR_CFLAGS  += $(INC_FLAGS)

ifneq ($(WAVE),)
CDEFINES += -DTRACE_ON
endif

ifeq ($(ITRACE),1)
CAPSTONE_DIR := $(abspath $(NPC_HOME)/../nemu/tools/capstone)
CAPSTONE_LIB := $(CAPSTONE_DIR)/repo/libcapstone.so.5
ITRACE_CFLAGS := -DITRACE -DCAPSTONE_LIB=$(CAPSTONE_LIB) -I$(CAPSTONE_DIR)/repo/include
CDEFINES += $(ITRACE_CFLAGS)
LDFLAGS += -ldl

$(SIM_BIN): $(CAPSTONE_LIB)

$(CAPSTONE_LIB):
	$(MAKE) -C $(CAPSTONE_DIR)
endif

ifeq ($(MTRACE),1)
CDEFINES += -DMTRACE
endif

ifeq ($(DIFFTEST),1)
# ifeq ($(TOPNAME),ysyxSoCFull)
# $(error SoC DiffTest initialization is not implemented; use DIFFTEST=0)
# endif
CDEFINES += -DDIFFTEST
SIM_CSRC += $(CSRC_DIR)/difftest/dut.cpp
LDFLAGS += -ldl
NPC_ARGS += --diff=$(NPC_HOME)/../nemu/build/riscv32-nemu-interpreter-so
endif

ifneq ($(strip $(MAXCYCLE)),)
CXXFLAGS += -DDEBUG_TIME -DMAX_CYCLE=$(MAXCYCLE)
endif

include $(NPC_HOME)/chisel.mk

default: sim
run: sim-run
sim: $(SIM_BIN)

$(SIM_BIN): $(NPC_HOME)/build/rtl/filelist.f $(wildcard $(NPC_VSRCS)) $(SIM_CSRC) $(HDRS) \
            $(NPC_HOME)/Makefile $(wildcard $(NPC_HOME)/config.mk) $(NPC_HOME)/build/sim/flags
	$(call git_commit, "sim RTL") # DO NOT REMOVE THIS LINE!!!
	$(RM) -r $(NPC_HOME)/build/sim/obj_dir
	$(VERILATOR) $(VERILATOR_CFLAGS) --Mdir $(NPC_HOME)/build/sim/obj_dir -o $(SIM_BIN) \
		$(SIM_VSRC) $(SIM_CSRC) \
		-CFLAGS "-I$(CSRC_DIR) $(CDEFINES) $(CXXFLAGS)" \
		$(if $(strip $(LDFLAGS)),-LDFLAGS "$(LDFLAGS)")

# Rebuild when command-line options change.
$(NPC_HOME)/build/sim/flags: FORCE
	@mkdir -p $(@D)
	@printf '%s\n' '$(VERILATOR) $(VERILATOR_CFLAGS)' '$(CDEFINES) $(CXXFLAGS)' '$(LDFLAGS)' > $@.tmp
	@cmp -s $@.tmp $@ || mv $@.tmp $@
	@$(RM) $@.tmp

sim-run: $(SIM_BIN)
	@echo "ARCH=$(ARCH) TOP=$(TOPNAME) IMG=$(IMG)"
	@NPC_VCD="$(VCD)" $(SIM_BIN) $(NPC_ARGS) "$(IMG)"

gdb: CXXFLAGS += -g -O0
gdb: $(SIM_BIN)
	@NPC_VCD="$(VCD)" gdb --args "$(SIM_BIN)" $(NPC_ARGS) "$(IMG)"

sim-wave:
	@$(MAKE) -s sim-run WAVE=1

wave:
	gtkwave "$(VCD)" &

lint: verilog
	$(VERILATOR) --lint-only --top-module $(TOPNAME) --l2-name top \
		--timescale 1ns/1ns --no-timing -Wno-fatal $(INC_FLAGS) $(SIM_VSRC)

clean:
	$(RM) -r $(NPC_HOME)/build

.PHONY: default run sim sim-run gdb sim-wave wave lint clean FORCE
.DELETE_ON_ERROR:

-include $(NPC_HOME)/../Makefile
