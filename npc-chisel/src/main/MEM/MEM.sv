`define S_IDLE
`define S_WAIT

module MEM (
  input  wire        clk,
  input  wire        rst
  input  wire        reqValid,
  output wire        reqReady,
  input  wire [31:0] addr,
  input  wire        wen,
  input  wire [31:0] wdata,
  input  wire [3:0]  wmask,
  output wire        respValid,
  input  wire        respReady,
  output reg  [31:0] rdata,
  output wire        error
);
`ifndef SYNTHESIS
  import "DPI-C" function int unsigned pmem_read(input int unsigned raddr);
  import "DPI-C" function void pmem_write(input int unsigned waddr, input int unsigned wdata, input byte wmask);
  
  reg        state;
  reg        next_state

  always @(posedge clk) begin 
    if (rst) begin 
      state <= `S_IDLE; 
    end else begin 
      state <= next_state; 
    end     
  end 

  always @(*) begin 
    case(state)
      `S_IDLE: begin 
        next_state = reqValid && reqReady `S_RESP :`S_IDLE
      end 

    endcase 
  end 

  

  assign rdata = pmem_read(addr);

  always @(posedge clk) begin
    if (wen) pmem_write(addr, wdata, {4'b0, wmask});
  end
`endif
endmodule
