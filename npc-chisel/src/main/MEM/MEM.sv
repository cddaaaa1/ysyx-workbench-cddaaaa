module MEM (
  input  wire        clk,
  input  wire        rst,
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
  
  parameter logic [1:0] s_idle = 2'b00, s_access = 2'b01, s_resp = 2'b10;
  parameter logic [7:0] EXTRA_WAIT = 8'd2;

  reg [1:0]  state, next_state;
  reg [31:0] addr_q, wdata_q;
  reg [3:0]  wmask_q;
  reg        wen_q;

  reg [7:0]  wait_counter;

  always @(posedge clk) begin
    if (rst) state <= s_idle;
    else     state <= next_state;
  end

  always @ (*) begin
    next_state = state;
    case (state)
      s_idle:   if (reqValid && reqReady) next_state = s_access;
      s_access: if (wait_counter == 0) next_state = s_resp;
      s_resp:   if (respReady) next_state = s_idle;
      default:  next_state = s_idle;
    endcase
  end

  assign reqReady  = (state == s_idle) && !rst;
  assign respValid = (state == s_resp) && !rst;
  assign error     = 1'b0;

  always @(posedge clk) begin
    if (rst) begin
      wait_counter <= '0;
      rdata <= '0;
    end else if (state == s_idle && next_state == s_access) begin
      addr_q  <= addr;
      wen_q   <= wen;
      wdata_q <= wdata;
      wmask_q <= wmask;
      wait_counter <= EXTRA_WAIT;
    end else if (state == s_access) begin
      if (wait_counter > 0) begin
        wait_counter <= wait_counter - 1;
      end else if (wen_q) begin
        pmem_write(addr_q, wdata_q, {4'b0, wmask_q});
        rdata <= '0;
      end else begin
        rdata <= pmem_read(addr_q);
      end
    end
  end
`endif
endmodule
