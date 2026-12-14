# 规划

**目前进度**：C4-实现AXI4-Lite接口的UART功能，总线错误响应未完成因为未实现异常处理 

**规划**
- B1 异常: 在当前多周期核上跑通 ecall/mret
- C4 收尾: 取指、load、store 遇到总线错误时都能进入对应异常; 实现CLINT 
- C5 Soc : 
- B3 Icache 
- B4 流水线
