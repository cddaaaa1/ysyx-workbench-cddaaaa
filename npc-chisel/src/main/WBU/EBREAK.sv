module EBREAK(
  input clk, 
  input is_ebreak,
  input [31:0] a0
);
  import "DPI-C" function void ebreak(input int code);
  always @(posedge clk) begin
    if(is_ebreak)
      ebreak(a0);
  end
endmodule