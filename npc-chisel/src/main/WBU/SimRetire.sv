module SimRetire (
  input logic        clk,
  input logic        commit,
  input logic [31:0] pc,
  input logic [31:0] inst
);
`ifndef SYNTHESIS
  import "DPI-C" function void sim_retire(input int pc, input int inst);

  always @(posedge clk) begin
    if (commit)
      sim_retire(pc, inst);
  end
`endif
endmodule
