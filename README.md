# Gephi Color Manager

一个给 **Gephi 0.11.4** 用的颜色管理插件：把「按分类或数值给节点、边上色」变得可见、可改、可复用。

它不会替代 Gephi 的布局或绘图，只专注于两件事：

- **分类颜色**：管理当前工作区里节点或边的 **Partition** 颜色，支持逐类改色、批量套用配色、保存 / 导入 / 导出配色。
- **连续渐变**：管理当前工作区里节点或边的 **Ranking** 颜色渐变，支持内置渐变梯度、增删色标、调整颜色和位置、反转以及撤销。

![节点 / 边分区颜色管理](docs/screenshots/after-okabe-ito.png)

![Ranking 颜色渐变管理](docs/screenshots/ranking-gradient.png)

> 截图来自真实 Gephi 项目的副本：节点按 `Order` 分为 23 类、共 659 个节点；`Degree` 排名的 659 个节点应用了 Viridis 渐变。截图中也可见边的 `corr` 数值排名。

## 安装

需要 **Gephi 0.11.4**（本插件以它为目标版本开发和测试）。

1. 从本仓库的 Releases 下载 `gephi-color-manager-0.2.1.nbm`。
2. 打开 Gephi 的 **工具 → 插件 → 已下载**（Tools → Plugins → Downloaded），添加下载的 NBM，然后按提示安装并重启 Gephi。
3. 重启后，**工具（Tools）** 菜单中会出现两个入口：
   - **管理节点 / 边分区颜色…**
   - **管理 Ranking 渐变颜色…**

也可以使用 `mvn -DskipTests package` 自己构建 NBM（见下文）。

## 使用一：节点 / 边分区颜色

1. 在 Gephi 中打开项目，到 **外观 → 节点 / 边 → 分区（Partition）**，选择一列分类并点「应用」。插件读取的是当前外观模型中的分区。
2. 打开 **工具 → 管理节点 / 边分区颜色…**。
3. 在「当前分区颜色」上方选择 **节点** 或 **边**，「分类列」下拉框就只列出该类型的分区；切换后表格显示该分区的类别、节点/边数和当前颜色。
4. 在左侧表格中选一行（按住 `Ctrl` / `Shift` 可多选）：
   - 在「选中颜色」框输入 `#RRGGBB` 或 `RGB`，点「应用」。
   - 或点「调色盘…」使用系统取色器；双击行也能打开取色器。
5. 在右侧配色库选中一套配色后：
   - **应用到全部** 把整套配色套到当前分区全部类别；
   - **应用到选中** 只给表格里选中的类别套用；
   - 配色色数少于类别数时按顺序循环使用。
6. 修改会立即写回当前 Gephi 图。点 **撤销上一步**（最多 40 步）或 **恢复打开时** 可以回退。

### 配色的保存、导入、导出

- **保存为我的配色**：把表格中当前的颜色序列保存到「我的配色」，保存在 Gephi 的 Java 用户配置里，重启后仍在。同名保存会先确认覆盖。
- **导入配色…**：支持 GIMP Palette（`.gpl`，以 `GIMP Palette` 开头、每行 `R G B`）以及 `.txt` / `.hex`（每行一个 `#RRGGBB` 或 `RRGGBB`，也接受 3 位简写）。
- **导出配色…**：导出为 `.gpl` 或十六进制色表，可带到其他电脑或配色工具。
- 内置 15 套配色：Okabe–Ito、Tol Bright、NPG、AAAS、Lancet、NEJM、JAMA、ColorBrewer Set1 / Set2 / Set3 / Dark2 / Paired / Pastel1、Tableau 10、Viridis。删除只影响「我的配色」里的自建配色。

## 使用二：Ranking 渐变颜色

Ranking 颜色渐变是 Gephi 里「数值列 → 颜色」的连续映射。

1. 先到 **外观 → 节点 / 边 → 排名（Ranking）** 选择一个数值列（如 `Degree`、`Betweenness Centrality` 或边上的数值列），并应用它的颜色渐变。
2. 打开 **工具 → 管理 Ranking 渐变颜色…**。
3. 在顶部「排名列」切换节点或边的数值排名。插件显示当前色标、数值范围、节点/边数量和渐变预览。
4. 可以：
   - 选中右侧内置渐变后点 **套用所选预设（仅预览）**；
   - 编辑色标的十六进制颜色、位置百分比后点 **应用色标**；
   - **添加色标**、**删除色标**、**反转渐变**；
   - **撤销上一步**、**还原为已应用**（最多 40 步预览记录）。
5. **所有编辑都先留在预览里**：上方实心预览条显示你正在编辑的效果，下面较细的条显示当前已写入 Gephi 的渐变。点 **应用到 Gephi** 才会写入当前排名；撤销和「还原为已应用」也只会改预览。
6. 应用后会立即刷新 Gephi 的节点或边颜色。关闭对话框不代替保存工程；请自行保存 `.gephi` 项目文件。

内置 14 套渐变：Viridis、Magma、Blues、Greens、Oranges、Reds、Purples、YlOrRd、YlGnBu、RdBu、BrBG、RdYlBu、Spectral、Cividis。节点和边的 Ranking 都支持。

## 和「图例导出」插件配合

本插件只负责改颜色，不会替你重绘别的程序已经导出的图片。建议顺序：

1. 在 Gephi 颜色管理里选好配色并确认写回；
2. 再打开 Gephi Legend Exporter 导出图例，让它读取更新后的颜色；
3. 重新把图例放到论文图版里。

本插件与图例导出插件相互独立，可以一起安装，也可以单独使用。本插件不导出图例；Ranking 渐变的图例导出不在本版本范围内。

## 范围与注意事项

- 处理的是**当前工作区**中 Gephi 外观面板里的节点 / 边 **Partition** 和 **Ranking** 颜色模型（`PartitionElementColorTransformer` / `RankingElementColorTransformer`）。
- 分区颜色模式管理的是**当前**分区；不会扫描项目里历史上用过的所有颜色。切换项目或外观设置后，请重新打开对话框或点「重新读取」。
- Ranking 模式只修改**颜色渐变**（色标颜色、位置、数量），不改变数值列本身、数值到颜色的范围或量化规则。
- 改色写回 Gephi 当前工程；是否保留到下次打开取决于你是否保存 Gephi 工程。
- 这是一套**独立的**插件，不依赖 Gephi Legend Exporter；两者可以一起装。
- 插件不联网，不上传项目或配色数据。

## 已验证

- Windows、Gephi 0.11.4。构建使用 JDK 25，字节码目标为 Java 17（Gephi 0.11.4 运行时）。
- 用真实 Gephi 项目的副本做了回归验证：659 节点、10,330 边、23 个 `Order` 分类；「节点 / 边」选项切换与下拉过滤、节点 / 边的分区颜色读取、调色板应用、撤销、配色导入导出；节点 `Degree` Ranking（659 节点）和边 `corr` Ranking（10,330 边）的渐变读取、预设、增删色标、HEX 编辑、预览、写回和撤销。
- 分区颜色界面：[after-okabe-ito.png](docs/screenshots/after-okabe-ito.png)、[节点 / 边选项切换到边后的界面](docs/screenshots/node-edge-toggle.png)；Ranking 界面：[ranking-gradient.png](docs/screenshots/ranking-gradient.png)、[ranking-gradient-edge.png](docs/screenshots/ranking-gradient-edge.png)（均为真实项目副本的烟测截图）。

## 从源码构建

需要 JDK 17+ 和 Maven：

```powershell
mvn -DskipTests compile   # 只编译
mvn -DskipTests package   # 产出 NBM
```

产物在 `target/gephi-color-manager-0.2.1.nbm`。如果本地没有依赖，首次构建不要加 `-o`。

`tools/` 下保留了在真实 Gephi 项目**副本**上运行的烟测程序（不面向普通用户；需要 Gephi 0.11.4 的运行时 classpath 和项目副本）。开发用的 `target/`、`output/`、`_refs/`、`.tools/` 已在 `.gitignore` 中忽略。

## 许可与说明

MIT License，见 [LICENSE.txt](LICENSE.txt)。

本项目由 AI 协助开发；在把它用于正式论文出图前，建议先在 Gephi 工程副本上试一次，并确认最终导出的图例与节点 / 边颜色一致。

### 更新记录

**0.2.1**

- 在「当前分区颜色」上方增加「节点 / 边」选项；分类列下拉框只显示所选类型的分区，并分别记住上次选中的列。
- 无对应分区时选项自动禁用并给出提示；“重新读取”后仍保留当前类型。

**0.2.0**

- 新增边分区颜色管理：节点 / 边分区可在同一对话框切换、编辑并写回。
- 新增 Ranking 颜色渐变管理：节点和边的数值排名、14 套连续 / 发散渐变、色标增删与位置编辑、反转、预览、应用、撤销。
- 修复分区表列名与内容错位，分类名称可完整显示；改进配色面板布局。
- 原有 v0.1 的节点分区、配色保存 / 导入 / 导出、撤销 / 恢复功能保持不变。

**0.1.0**

- 首个版本：节点 Partition 配色管理、内置配色、自定义配色保存 / 导入 / 导出、撤销与恢复。
