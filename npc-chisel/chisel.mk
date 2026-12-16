CHISEL_SRCS := $(shell find $(NPC_HOME)/src/main \( -type d -o -name '*.scala' -o -name '*.sv' \))
NPC_VSRCS = $(abspath $(addprefix $(NPC_HOME)/build/rtl/,$(file <$(NPC_HOME)/build/rtl/filelist.f)))

test:
	mill -i test

verilog: $(NPC_HOME)/build/rtl/filelist.f

$(NPC_HOME)/build/rtl/filelist.f: $(CHISEL_SRCS) $(NPC_HOME)/build.mill $(NPC_HOME)/chisel.mk \
                                 $(if $(filter-out $(wildcard $(NPC_VSRCS)),$(NPC_VSRCS)),FORCE)
	$(call git_commit, "generate verilog")
	@mkdir -p $(@D)
	RESET_PC=$(RESET_PC) mill -i runMain Elaborate --target-dir $(@D)
	@test -s $@
	@touch $@

help:
	RESET_PC=$(RESET_PC) mill -i runMain Elaborate --help

reformat:
	mill -i __.reformat

checkformat:
	mill -i __.checkFormat

bsp:
	mill -i mill.bsp.BSP/install

idea:
	mill -i mill.idea.GenIdea/idea

.PHONY: test verilog help reformat checkformat bsp idea
