CHISEL_SRCS := $(shell find $(NPC_HOME)/src/main \( -type d -o -name '*.scala' -o -name '*.sv' \))
NPC_VSRCS = $(abspath $(addprefix $(NPC_HOME)/build/rtl/,$(file <$(NPC_HOME)/build/rtl/filelist.f)))
RTL_CONFIG := $(NPC_HOME)/build/rtl/.config
RTL_CONFIG_CONTENT := ARCH=$(ARCH)\nRESET_PC=$(RESET_PC)
RTL_CONFIG_CHANGED := $(shell printf '$(RTL_CONFIG_CONTENT)\n' | cmp -s - '$(RTL_CONFIG)' || echo FORCE)

test:
	mill -i test

verilog: $(NPC_HOME)/build/rtl/filelist.f

$(NPC_HOME)/build/rtl/filelist.f: $(CHISEL_SRCS) $(NPC_HOME)/build.mill $(NPC_HOME)/chisel.mk \
                                 $(RTL_CONFIG_CHANGED) \
                                 $(if $(filter-out $(wildcard $(NPC_VSRCS)),$(NPC_VSRCS)),FORCE)
	$(call git_commit, "generate verilog")
	@mkdir -p $(@D)
	@printf '%s\n' 'ARCH=$(ARCH)' 'RESET_PC=$(RESET_PC)' > $(RTL_CONFIG)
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

.PHONY: test verilog help reformat checkformat bsp idea FORCE
