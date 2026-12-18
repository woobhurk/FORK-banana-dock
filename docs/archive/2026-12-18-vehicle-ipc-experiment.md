# 多进程车控实验参考

> 整理日期为 2026-12-18。资料类型为历史源码实验参考，证据来自源码静态阅读。独立进程隔离、断连恢复和车机实际效果的验证状态均为待验证。

## 1. 来源和适用范围

- 历史源码基线为提交 `5d52c3c1a9de5527bd824ee44408dc18910f4a3d`。
- 基线中的三个实验文件合计 611 行，位于 `app/src/main/java/com/car/dockbar/vehicle/`。
- 实验的接入状态为 `VehicleControlService` 未在 Manifest 注册，三个文件的引用集中在实验内部和文档中。
- 当前运行链路在应用进程内直接使用 `VehicleController`。当前车控规则见[车控接口和安全边界](../vehicle-and-diagnostics.md#2-车控接口和安全边界)。
- 本文用于后续研究车控进程隔离、跨进程状态同步和连接恢复。历史设备描述与崩溃归因按第 4 节的证据边界使用。

| 历史文件 | 主要职责 | 参考入口 |
| --- | --- | --- |
| `VehicleClient.kt` | 主进程代理、服务连接、状态镜像和异步诊断请求 | `conn`、`subscribe()`、`debugRead()`、`debugWrite()` |
| `VehicleControlService.kt` | 服务端命令分发、后台执行、状态广播和初始化诊断 | `incoming`、`onCreate()`、`broadcast()`、`handleDebug()` |
| `VehicleProtocol.kt` | Messenger 消息类型、Bundle 键名、命令名和状态编解码 | `MSG_*`、`CMD_*`、`encodeState()`、`decodeState()` |

## 2. 可借鉴的机制

### 2.1 独立进程持有车控实例

实验将主进程的 `VehicleClient` 与设计运行在 `:car` 进程的 `VehicleControlService` 分开。服务端持有本进程的 `VehicleController` 实例，主进程通过 Messenger 发送命令并接收状态。

隔离目标是缩小厂商 native 调用异常对 Dock 界面的影响范围。Android 服务的进程归属由 Manifest 中的 `android:process` 配置决定，实验的实际隔离效果需要完整接入后的运行证据。

服务端在 `onCreate()` 中创建 `HandlerThread`，把初始化和高层命令转发放入后台执行，在 `onDestroy()` 中撤销轮询、移除状态监听并退出线程。这部分可以用于理解服务端资源的生命周期。

### 2.2 断连反馈和递增重连间隔

`VehicleClient.conn` 在服务连接后保存 Messenger、重置绑定尝试次数并订阅状态。连接断开时清理远端引用、设置 `available = false`、累加断连次数并记录日志。

重连等待时间按 `2000L * diedCount` 递增，上限为 30 秒。该策略可以用于研究如何降低连续连接失败时的重试频率。

客户端断连后保留最近一次状态镜像，可用性单独通过 `available` 表示。后续状态契约需要明确最近状态的时效，以及断连期间界面采用的显示与交互规则。

### 2.3 订阅即回快照，后续推送变化

服务端收到订阅消息后立即发送 `VehicleController.state`，使客户端及时获得已有状态。后续控制器状态通过监听器广播给订阅者。

广播时先复制订阅列表，再逐个发送，最后移除发送失败的客户端。客户端更新本地状态镜像，并把状态通知投递到主线程。

这组流程可以作为跨进程状态订阅的参考，尤其是首次同步、订阅者清理和主线程交付。

### 2.4 每次诊断请求携带独立回复地址

`debugRead()` 和 `debugWrite()` 为各自的请求创建回复 Messenger，通过 `Message.replyTo` 交给服务端，结果由主线程 Handler 交付给回调。

服务端 `handleDebug()` 根据请求内容执行读取或写入，并向对应的 `replyTo` 返回结果。其中诊断写入经过 `HvacCommands.submit()`，执行阶段保留车控门禁检查。

这部分可以用于研究异步诊断请求与调用方回调的对应关系。

### 2.5 集中维护通信约定

`VehicleProtocol` 集中定义消息类型、命令名和 Bundle 键名，客户端与服务端共用编解码函数。温度空值编码为 `Float.NaN`，解码时恢复为可空温度。

集中维护协议有助于核对双方使用的字段、空值语义和命令参数。后续协议范围以当前状态模型及真实调用方需求为准。

## 3. 已知缺口和复用边界

| 主题 | 基线源码事实 | 后续设计关注点 |
| --- | --- | --- |
| 停止与重连 | `stop()` 清理连接标志和远端引用，`ctx` 与已排队重连任务仍被保留 | 停止时撤销重连任务，处理绑定中的停止和迟到连接回调 |
| 请求结束 | 诊断请求通过收到回复或发送异常回调结束，等待回复的超时路径缺失 | 定义请求超时、取消和重复回包处理 |
| 状态时效 | 客户端收到状态后将 `available` 置为 `true`，断连回调将其置为 `false` | 明确状态陈旧判定和重新连接后的同步规则 |
| 协议覆盖 | 状态编解码仅覆盖基线中的部分字段，协议版本和连接世代字段缺失 | 逐项核对当前状态，定义字段兼容性与过期数据处理 |
| 轮询调度 | 服务端按 `REFRESH_MS = 1000L` 投递刷新请求 | 沿用当前分组调度的周期、合并及执行约束 |
| 多进程接入 | 服务注册、生产调用迁移和完整进程生命周期属于接入环节 | 明确各进程的初始化职责、配置同步和服务恢复方式 |

当前 `VehicleController.State` 中的 `acOn`、`tempDualOn`、副驾座椅状态、前后挡除霜、方向盘加热和舒适功能可用性均超出旧协议的编码范围。状态字段以当前模型为准。[当前状态模型](../../app/src/main/java/com/car/dockbar/vehicle/VehicleController.kt)

旧诊断写回包中的 `KEY_WRITE_OK` 来源为 `VehicleBridge.writeInt()` 的返回值，客户端据此显示“写入成功”或“写入失败”。后续结果表达沿用当前调用接受与真实事件、读回分开的语义，车辆物理效果通过设备观察确认。[当前写入保护](../vehicle-and-diagnostics.md#23-写入保护)

## 4. 崩溃记录的证据边界

旧服务注释包含当时设备上 native SIGSEGV 的描述，并以此说明进程隔离的动机。该描述属于历史源码注释，本文的证据范围为静态源码。

`onServiceDisconnected()` 提供连接断开事件。具体原因需要结合设备进程退出记录、native 崩溃文件、系统日志和实际观察判断。当前诊断与崩溃排查入口见[车控与诊断](../vehicle-and-diagnostics.md#4-诊断日志和崩溃排查)。

## 5. 当前实现的复用入口

| 需要研究的内容 | 当前入口 |
| --- | --- |
| 高层车控操作、状态模型与显示归并 | [VehicleController.kt](../../app/src/main/java/com/car/dockbar/vehicle/VehicleController.kt) |
| 写入队列、提交及执行门禁、连接世代校验 | [HvacCommands.kt](../../app/src/main/java/com/car/dockbar/vehicle/HvacCommands.kt) |
| 分组轮询周期与请求合并 | [VehicleRefreshQueue.kt](../../app/src/main/java/com/car/dockbar/vehicle/VehicleRefreshQueue.kt) |
| 厂商接口适配与底层读写 | [VehicleBridge.kt](../../app/src/main/java/com/car/dockbar/vehicle/VehicleBridge.kt) |
| 功能号、区域和用户通道配置 | [VehicleChannels.kt](../../app/src/main/java/com/car/dockbar/config/VehicleChannels.kt) |

后续跨进程方案需要保留这些入口承载的状态语义、写入门禁和调度约束，并明确它们在各进程中的归属。

## 6. 读取历史源码

在仓库根目录执行以下命令，Git 将对应提交中的文件内容输出到终端。

```bash
git show 5d52c3c1a9de5527bd824ee44408dc18910f4a3d:app/src/main/java/com/car/dockbar/vehicle/VehicleClient.kt
git show 5d52c3c1a9de5527bd824ee44408dc18910f4a3d:app/src/main/java/com/car/dockbar/vehicle/VehicleControlService.kt
git show 5d52c3c1a9de5527bd824ee44408dc18910f4a3d:app/src/main/java/com/car/dockbar/vehicle/VehicleProtocol.kt
```

完整实现、原始注释和参数定义均可通过这组固定提交命令查阅。历史资料入口见[历史交接与 oneOS 厂商参考](../history-and-oem-reference.md#14-多进程车控实验)。
