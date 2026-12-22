<h1 align="center">Better Questing Modern</h1>
<p align="center"><a href="https://github.com/Yang120231/BetterQuestingModern/releases/latest">下载正式版</a></p>
<p align="center">在全屏地图中浏览、追踪和编辑任务，保留原有任务布局与玩家进度。</p>
<p align="center">
  <img src="https://img.shields.io/badge/Minecraft-1.7.10-548342?style=for-the-badge" alt="Minecraft 1.7.10">
  <a href="https://github.com/GTNewHorizons/BetterQuesting"><img src="https://img.shields.io/badge/Better_Questing-3.8.94--GTNH-386c91?style=for-the-badge" alt="Better Questing 3.8.94-GTNH"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-MIT-d97706?style=for-the-badge" alt="MIT"></a>
</p>
<p align="center"><a href="README.md">English</a> · <b>简体中文</b></p>

Better Questing Modern 为 Better Questing 3.8.94-GTNH 提供现代化任务书界面，运行目标为 Minecraft 1.7.10 和 Forge 10.13.4.1614。

打开已有存档即可使用原有章节、任务坐标和前置关系，无需转换任务库。BQM 继续使用 Better Questing 的任务数据库、任务进度、队伍同步、任务检测和奖励接口。BQM 保存的视觉属性独立位于当前存档的 betterquesting/modern/visuals.dat。

## 功能

- 全屏任务画布，支持平移、鼠标指针中心缩放、缩放复位和章节自适应。
- 章节导航栏，保存每个存档的章节选择、画布位置和缩放比例。
- 任务节点状态、任务图标、进度条、任务名称、研究提示和跨章节依赖标识。
- 直线、折线和平滑曲线连线，连线颜色随任务状态变化。
- 方形、圆形、菱形、六边形、圆角矩形和齿轮节点形状。
- 任务卡随目标、奖励行数和描述调整高度。悬停左右箭头可查看前置和后续任务，移入列表点击任务即可切换。
- 通过 Better Questing 原生网络接口完成任务检测、任务提交和奖励领取。
- Ctrl+F 搜索任务名称、描述、章节、物品名称和任务目标文本。
- 点击目标或奖励物品查看 NEI 配方，悬停时按 R 查看配方、按 U 查看用途。
- 任务追踪 HUD，支持追踪数量、尺寸、不透明度和位置设置。
- 任务书统一使用工业远征风格，地图背景半透明，按钮使用原版纹理并跟随资源包。
- 可视化编辑器，支持创建、删除、复制、移动、缩放、多选、框选、对齐、等距分布和网格吸附。
- 可视化依赖编辑，支持连接、解除依赖、切换连线可见性和循环依赖检查。
- 文字、图片和装饰框。
- 编辑备份、恢复、撤销、重做、版本冲突检测和多人编辑同步。
- 研究中心可读取 `BetterQuestingResearch` 的研究注册表，显示研究分类、前置研究、研究点数余额和研究状态。
- 研究页面与研究系统通过公开 API 连接，任务书界面不直接保存研究进度。
- 研究提示接口，继续支持外部模组提供本地化研究名称和状态文本。
- 简体中文和英文语言文件。

## 安装

将 `BetterQuestingModern` 的正式 JAR 放入客户端的 mods 目录。启用研究台、研究点数和科技解锁时，客户端与服务端都要安装 `BetterQuestingResearch`。

运行环境需要以下组件。

- Minecraft 1.7.10
- Forge 10.13.4.1614
- Better Questing 3.8.94-GTNH
- GTNHLib 0.11.58
- BetterQuestingResearch 0.1.0 用于可选的研究系统
- Not Enough Items 2.8.176-GTNH 为可选依赖

BQM 使用 Better Questing 的原有任务数据和存档。首次进入已有存档时会直接读取当前任务库，视觉属性目录会在首次编辑或保存时创建。

## 使用

默认按 Grave 键打开现代任务书。Better Questing 原有任务书入口会自动切换到 BQM，设置中的 replaceBook 可以关闭替换。

点击任务卡的“目标”标题检测提交。待领取页面分为普通奖励和选择奖励。普通奖励可以领取本章或全部，含选择项的任务按整条任务列入选择奖励。打开任务后，每组左键选一件，等服务器确认后点击“领取奖励”，固定奖励随任务一起领取。悬停物品时仍可按 R 查看配方、按 U 查看用途。

任务书设置中的背景透明度滑块可调整地图背景。拖动时可直接预览，点击保存或关闭任务书后写入客户端配置。

编辑模式要求玩家拥有 OP 权限，并且 Better Questing 的编辑模式已开启。独立服务端编辑时，客户端和服务端必须安装相同版本的 BQM。服务端执行权限判断、输入验证、数据写入和同步，客户端不会直接修改任务进度。

## 编辑数据安全

BQM 编辑器读取并写回 Better Questing 的任务定义和章节定义，同时保存现有任务进度。任务 UUID、章节 UUID、任务目标、奖励对象、依赖类型和第三方注册对象的序列化数据会随 Better Questing 数据一起保留。

编辑写入使用临时文件和原子替换。失败时会恢复内存中的任务定义，上一份任务书保存在当前存档的 betterquesting/modern/previous.dat。手动备份位于 backup.dat。

研究数据和研究台系统由 `BetterQuestingResearch` 保存和处理。BetterQuestingModern 只读取其客户端状态并绘制研究中心页面。

## 构建

在仓库根目录执行以下命令即可独立构建，无需下载研究模组。Gradle 守护进程使用 JDK 25，游戏客户端使用 Java 8。

```powershell
.\gradlew.bat build
```

正式文件为 `build/libs/BetterQuestingModern-1.0.0.jar`。

## 兼容性

BQM 1.0.0 以 Better Questing 3.8.94-GTNH 的 API 和数据格式为基准，目标加载器为 Forge 10.13.4.1614。默认直接显示章节列表。只有客户端加载 BetterQuestingResearch 后，侧栏才会显示「任务手册」「科技总览」「研究中心」三个入口。

Better Questing 其他版本可能存在任务、奖励、章节或网络接口差异。使用其他版本前需要重新核对 API 和实际安装 JAR。

复杂第三方任务和奖励会优先显示可识别的摘要。无法安全摘要的对象会显示注册 ID。BQM 不会为了显示未知对象而重建或替换第三方对象。

## 许可协议

本项目的原创代码和原创资源采用 [MIT 许可证](LICENSE)。欢迎整合包收录、修改和再分发，请随副本保留版权及许可声明。第三方内容和依赖遵循各自的许可协议。
