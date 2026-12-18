module SimRetire (
  input logic        clk,
  input logic        commit,
  input logic [31:0] pc,
  input logic [31:0] inst,
  input logic        is_skip_ref
);
`ifndef SYNTHESIS
  import "DPI-C" function void sim_retire(input int pc, input int inst, input bit is_skip_ref);

  always @(posedge clk) begin
    if (commit)
      sim_retire(pc, inst, is_skip_ref);
  end
`endif
endmodule
