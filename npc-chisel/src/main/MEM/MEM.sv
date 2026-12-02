module MEM (
  input  wire        clk,
  input  wire [31:0] addr,
  input  wire        ren,
  input  wire        wen,
  input  wire [31:0] wdata,
  input  wire [3:0]  wmask,
  output reg  [31:0] rdata
);
`ifndef SYNTHESIS
  import "DPI-C" function int unsigned pmem_read(input int unsigned raddr);
  import "DPI-C" function void pmem_write(input int unsigned waddr, input int unsigned wdata, input byte wmask);

  always @* begin
    if (ren) rdata = pmem_read(addr);
    else     rdata = 32'b0;
  end

  always @(posedge clk) begin
    if (wen) pmem_write(addr, wdata, {4'b0, wmask});
  end
`endif
endmodule
