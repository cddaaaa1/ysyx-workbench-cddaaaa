module CLINT (
  input  wire        clk,
  input  wire        rst,

  // AR
  input  wire [1:0]  arburst,
  input  wire [2:0]  arsize,
  input  wire [7:0]  arlen,
  input  wire [3:0]  arid,
  input  wire [31:0] araddr,
  input  wire        arvalid,
  output wire        arready,

  // R
  output wire        rlast,
  output wire [3:0]  rid,
  output reg  [31:0] rdata,
  output wire [1:0]  rresp,
  output wire        rvalid,
  input  wire        rready,

  // AW
  input  wire [1:0]  awburst,
  input  wire [2:0]  awsize,
  input  wire [7:0]  awlen,
  input  wire [3:0]  awid,
  input  wire [31:0] awaddr,
  input  wire        awvalid,
  output wire        awready,

  // W
  input  wire        wlast,
  input  wire [31:0] wdata,
  input  wire [3:0]  wstrb,
  input  wire        wvalid,
  output wire        wready,

  // B
  output wire [3:0]  bid,
  output wire [1:0]  bresp,
  output wire        bvalid,
  input  wire        bready
);
  assign rid   = 4'd0;
  assign bid   = 4'd0;
  assign rlast = rvalid;
`ifndef SYNTHESIS

  reg [63:0] mtime;
  reg [31:0] mtime_high_q;

  always @(posedge clk)begin
      if(rst)begin
          mtime <= 64'h0;
      end
      else begin
          mtime <= mtime + 1;
      end
  end
  
  parameter logic [1:0] s_idle = 2'b00, s_access = 2'b01, s_resp = 2'b10;
  parameter logic [7:0] DELAY = 8'd2;
  
  //read
  reg [1:0]  read_state, next_read_state;
  reg [31:0] araddr_q;
  reg [7:0]  read_wait_counter;

  always @(posedge clk) begin
    if (rst) read_state <= s_idle;
    else     read_state <= next_read_state;
  end

  always @ (*) begin
    next_read_state = read_state;
    case (read_state)
      s_idle:   if (arvalid && arready)     next_read_state = s_access;
      s_access: if (read_wait_counter == 0) next_read_state = s_resp;
      s_resp:   if (rready && rvalid)       next_read_state = s_idle;
      default:  next_read_state = s_idle;
    endcase
  end

  assign arready = (read_state == s_idle) && !rst;
  assign rvalid  = (read_state == s_resp) && !rst;
  assign rresp   = 2'b00;

  always @(posedge clk) begin
    if (rst) begin
      read_wait_counter <= '0;
      rdata <= '0;
      mtime_high_q <= '0;
    end else if (read_state == s_idle && next_read_state == s_access) begin
      araddr_q <= araddr;
      read_wait_counter <= DELAY;
    end else if (read_state == s_access) begin
      if (read_wait_counter > 0) begin
        read_wait_counter <= read_wait_counter - 1;
      end else begin
        if (araddr_q == 32'h2000_0000) begin 
          rdata <= mtime[31:0];
          mtime_high_q <= mtime[63:32]; 
        end 
        else if (araddr_q == 32'h2000_0004) rdata <= mtime_high_q;
      end
    end
  end  

  //write 
  reg [1:0]  write_state, next_write_state; 
  reg [31:0] awaddr_q, wdata_q; 
  reg [3:0]  wstrb_q; 
  reg [7:0]  write_wait_counter;
  reg        have_aw, have_w; 

  wire aw_fire = awvalid && awready;
  wire w_fire  = wvalid  && wready;
  
  always @(posedge clk) begin
    if (rst) write_state <= s_idle;
    else     write_state <= next_write_state;
  end

  always @ (*) begin
    next_write_state = write_state;
    case (write_state)
      s_idle:   if ((have_aw || aw_fire) && (have_w || w_fire)) next_write_state = s_access;
      s_access: if (write_wait_counter == 0)                    next_write_state = s_resp;
      s_resp:   if (bvalid && bready)                           next_write_state = s_idle;
      default:  next_write_state = s_idle;
    endcase
  end

  assign awready = (write_state == s_idle) && !have_aw && !rst;
  assign wready  = (write_state == s_idle) && !have_w  && !rst;
  assign bvalid  = (write_state == s_resp) && !rst;
  assign bresp   = 2'b00;

  always @(posedge clk) begin
    if (rst) begin
      write_wait_counter <= '0;
      have_aw <= 1'b0; 
      have_w <= 1'b0;
    end else if (write_state == s_idle) begin
      if (aw_fire) begin
        awaddr_q <= awaddr;
        have_aw  <= 1'b1;
      end
      if (w_fire) begin
        wdata_q <= wdata;
        wstrb_q <= wstrb;
        have_w  <= 1'b1;
      end
      write_wait_counter <= DELAY;
    end else if (write_state == s_access) begin
      if (write_wait_counter > 0) begin
        write_wait_counter <= write_wait_counter - 1;
      end else begin
        $error("error: write to CLINT is not allowed ");
      end
    end else if (write_state == s_resp && next_write_state == s_idle) begin 
      have_aw <= 1'b0; 
      have_w <= 1'b0; 
    end
  end
`endif
endmodule
