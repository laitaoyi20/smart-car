# 蓝牙遥控智能小车

STM32F103 + TB6612FNG + HC-06 蓝牙模块的四轮小车，可用安卓手机 App 直接遥控，**不依赖电脑和网络**。

## 一、功能

- 手机通过蓝牙（经典串口 SPP）连接小车，无需联网、无后端服务器
- 五个运动方向：前进、后退、左转（差速）、右转（差速）、原地左旋 / 原地右旋
- 三档速度：低速 50 / 中速 75 / 高速 100，可在行进中直接换档
- 点动控制：按住走、松手停；断连 500ms 自动制动
- 刹车采用短接制动（不是滑行），急停更干脆

## 二、目录结构

```
smart-car/
├── software/
│   ├── firmware/        STM32 固件（Keil MDK 工程，STM32F10x 标准外设库）
│   └── app/             安卓手机 App（Java + 原生 WebView/蓝牙 SPP）
├── hardware/            PCB 设计（立创 EDA）与扩展板原理图 PDF
└── structure/           机械结构（SolidWorks 底盘零件）
```

### software/firmware 关键文件

| 文件 | 作用 |
| --- | --- |
| `user/main.c` | 初始化 + 主循环 |
| `user/bluetooth.c` | USART1 收字节，5 字节帧解析与校验 |
| `user/control.c` | 命令字到电机的映射、500ms 断连保护 |
| `user/motor.c` | TB6612 方向控制 + TIM3 PWM（10 kHz） |
| `user/delay.c` | SysTick 毫秒计时 |
| `project.uvprojx` | Keil 工程文件 |

### software/app 关键文件

| 文件 | 作用 |
| --- | --- |
| `MainActivity.java` | 列出已配对蓝牙设备并连接 |
| `ControlActivity.java` | 横屏控制页：方向、刹车、三档速度、多指按住 |
| `EditActivity.java` | 编辑每个按钮的命令字（十六进制） |
| `BtLink.java` | 蓝牙 socket 单例 + 帧组包 |

## 三、通信协议

串口 **9600 / 8 / N / 1**，每帧 5 字节：

| 字节 | 含义 |
| --- | --- |
| 0 | 帧头 `0xAA` |
| 1 | 命令 CMD |
| 2 | 速度 SPEED（0~100） |
| 3 | 校验 `0xAA ^ CMD ^ SPEED` |
| 4 | 帧尾 `0x55` |

| CMD | 动作 |
| --- | --- |
| `0x00` | 停止（短接制动） |
| `0x01` | 前进 |
| `0x02` | 后退 |
| `0x03` | 左转（左轮 s/4，右轮 s） |
| `0x04` | 右转（左轮 s，右轮 s/4） |
| `0x05` | 原地左旋（固定 50） |
| `0x06` | 原地右旋（固定 50） |

示例：前进、速度 50 → `AA 01 32 99 55`

## 四、硬件引脚

| 信号 | STM32 引脚 | 说明 |
| --- | --- | --- |
| PWMA | PA7（TIM3_CH2） | 左电机 PWM，10 kHz |
| AIN1 / AIN2 | PB6 / PB5 | 左电机方向 |
| PWMB | PA6（TIM3_CH1） | 右电机 PWM，10 kHz |
| BIN1 / BIN2 | PB7 / PB8 | 右电机方向 |
| HC-06 TX → | PA10（USART1_RX） | 蓝牙接收 |
| HC-06 RX ← | PA9（USART1_TX） | 蓝牙发送 |

## 五、小组成员与实际分工

| 成员 | 负责方向 | 实际完成的工作 | 对应文件 / 模块 |
| --- | --- | --- | --- |
| **赖陶一** | 软件（后端） | 编写安卓 App：蓝牙设备扫描与配对连接（SPP，UUID `00001101-…`）、横屏控制页（前进/后退/差速转向/原地旋转/刹车、三档速度按钮、多指按住切换）、按钮命令字编辑页；定义并实现 5 字节帧的组包与 `0xAA^CMD^SPEED` 校验；实现按住 150ms 重发、松手/切后台/断连发送停车帧。配合调试固件端帧解析逻辑。 | `software/app/**`（`MainActivity`、`ControlActivity`、`EditActivity`、`BtLink`、`BtnConfig`）、固件 `user/bluetooth.c` 帧解析、`user/control.c` 命令映射 |
| **陈曙光** | 结构设计与制造、PCB 设计 | 使用 SolidWorks 完成小车底盘的建模与零件拆分（底盘主体 + 底盘零件），输出可加工模型；使用立创 EDA 完成驱动扩展板原理图与 PCB 设计，导出原理图 PDF 与工程文件。 | `structure/小车底盘.SLDPRT`、`structure/底盘-零件.SLDPRT`、`hardware/小车—扩展板_copy.eprj2`、`hardware/小车.pdf` |
| **王道宽** | 嵌入式代码烧录 | 在 Keil MDK 中导入工程、配置器件型号与下载器（ST-Link），完成编译与烧录；核对电机/蓝牙引脚与原理图一致；用串口助手发送测试帧验证固件接收正常，记录烧录与调试过程。 | `software/firmware/`（Keil 工程、`project.uvprojx`）、烧录与串口调试记录 |
| **杨旭** | 整车组装与测试 | 完成电机、轮组、TB6612、HC-06、电源的装配与走线；进行功能测试（前进/后退/转向/原地旋转/刹车/换档）并记录问题单；配合定位「刹车不生效」「行进中转弯失效」两个缺陷并复测确认修复。 | 整机装配、测试用例与问题记录 |

> 说明：以上分工按实际承担模块划分，每人对应的代码/图纸均可在本仓库中直接查到。

## 六、如何编译与烧录

### 固件

1. 安装 Keil MDK5 + STM32F10x 器件支持包
2. 打开 `software/firmware/project.uvprojx`
3. `Project → Rebuild all target files`
4. 用 ST-Link 下载到 STM32F103C8T6

### 手机 App

1. 安装 Android Studio 或用 `gradle assembleDebug` 编译
2. 生成 `app-debug.apk` 安装到手机
3. 手机先在系统设置里与 HC-06 配对（PIN 通常 `1234` 或 `0000`）
4. 打开 App → 选择设备 → 连接 → 横屏控制

## 七、已知限制

- 蓝牙为单向通信，固件不上报状态，App 无法确认指令是否执行
- 速度为 PWM 占空比，不是实际车速；电池电压下降时同档位会变慢
- 断连保护为 500ms，超出后自动制动
