.DEFAULT_GOAL := default

VERILATOR := verilator
SIM  ?= verilator
ARCH ?= minirv-npc

NPC_HOME := $(CURDIR)
-include $(NPC_HOME)/config.mk

ifeq ($(filter minirv-npc riscv32e-npc,$(ARCH)),)
$(error ARCH must be minirv-npc or riscv32e-npc; got "$(ARCH)")
endif
ifneq ($(SIM),verilator)
$(error SIM must be verilator; got "$(SIM)")
endif

TOPNAME := TOP
IMG ?= $(abspath $(NPC_HOME)/../am-kernels/tests/cpu-tests/build/dummy-minirv-npc.bin)
VCD ?= dump.vcd
SIM_BIN := $(NPC_HOME)/build/sim/sim-$(TOPNAME)
CSRC_DIR := $(NPC_HOME)/csrc

SIM_CSRC := $(wildcard $(CSRC_DIR)/*.cpp) $(wildcard $(CSRC_DIR)/monitor/*.cpp) $(wildcard $(CSRC_DIR)/monitor/sdb/*.cpp)
SIM_CSRC += $(CSRC_DIR)/monitor/sdb/watchpoint.c
HDRS := $(wildcard $(CSRC_DIR)/include/*.h $(CSRC_DIR)/monitor/*.h $(CSRC_DIR)/monitor/sdb/*.h)
LDFLAGS += -lreadline
NPC_ARGS ?= $(if $(filter 1,$(BATCH)),-b) --log=$(NPC_HOME)/build/sim/npc-log.txt

VERILATOR_CFLAGS  := -MMD -O3 --x-assign fast --x-initial fast --noassert --trace
VERILATOR_CFLAGS  += --build -j $(shell nproc) -cc --exe --top-module $(TOPNAME) --l2-name top
VERILATOR_CFLAGS  += --timescale 1ns/1ns --no-timing -Wno-fatal --autoflush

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
		-F $(NPC_HOME)/build/rtl/filelist.f $(SIM_CSRC) \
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

sim-wave:
	@$(MAKE) -s sim-run WAVE=1

wave:
	gtkwave "$(VCD)" &

lint: verilog
	$(VERILATOR) --lint-only --top-module $(TOPNAME) --l2-name top -F $(NPC_HOME)/build/rtl/filelist.f

clean:
	$(RM) -r $(NPC_HOME)/build

.PHONY: default run sim sim-run sim-wave wave lint clean FORCE
.DELETE_ON_ERROR:

-include $(NPC_HOME)/../Makefile
