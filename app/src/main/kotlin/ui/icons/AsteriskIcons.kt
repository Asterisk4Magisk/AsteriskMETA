// Copyright 2026, AsteriskMETA contributors
// SPDX-License-Identifier: GPL-3.0

package ui.icons

import androidx.compose.material.icons.automirrored.rounded.AltRoute
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Article
import androidx.compose.material.icons.automirrored.rounded.CompareArrows
import androidx.compose.material.icons.automirrored.rounded.Help
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Cable
import androidx.compose.material.icons.rounded.CellTower
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DataObject
import androidx.compose.material.icons.rounded.DataUsage
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.FilterAlt
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.HomeWork
import androidx.compose.material.icons.rounded.Http
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Policy
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.PublicOff
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SettingsEthernet
import androidx.compose.material.icons.rounded.SettingsInputComponent
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.UTurnLeft
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material.icons.rounded.ViewModule
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VpnLock
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.Icons as MaterialIcons

/** Central ownership point for the app's Material/Google icon language. */
internal object AsteriskIcons {
    object Rounded {
        val AccountTree: ImageVector get() = MaterialIcons.Rounded.AccountTree
        val Add: ImageVector get() = MaterialIcons.Rounded.Add
        val Apps: ImageVector get() = MaterialIcons.Rounded.Apps
        val ArrowDownward: ImageVector get() = MaterialIcons.Rounded.ArrowDownward
        val ArrowUpward: ImageVector get() = MaterialIcons.Rounded.ArrowUpward
        val AutoFixHigh: ImageVector get() = MaterialIcons.Rounded.AutoFixHigh
        val Bedtime: ImageVector get() = MaterialIcons.Rounded.Bedtime
        val Block: ImageVector get() = MaterialIcons.Rounded.Block
        val Bluetooth: ImageVector get() = MaterialIcons.Rounded.Bluetooth
        val BugReport: ImageVector get() = MaterialIcons.Rounded.BugReport
        val Cable: ImageVector get() = MaterialIcons.Rounded.Cable
        val CellTower: ImageVector get() = MaterialIcons.Rounded.CellTower
        val Check: ImageVector get() = MaterialIcons.Rounded.Check
        val CheckCircle: ImageVector get() = MaterialIcons.Rounded.CheckCircle
        val ChevronLeft: ImageVector get() = MaterialIcons.Rounded.ChevronLeft
        val ChevronRight: ImageVector get() = MaterialIcons.Rounded.ChevronRight
        val Clear: ImageVector get() = MaterialIcons.Rounded.Clear
        val Remove: ImageVector get() = MaterialIcons.Rounded.Remove
        val Close: ImageVector get() = MaterialIcons.Rounded.Close
        val CloudSync: ImageVector get() = MaterialIcons.Rounded.CloudSync
        val Code: ImageVector get() = MaterialIcons.Rounded.Code
        val Computer: ImageVector get() = MaterialIcons.Rounded.Computer
        val ContentCopy: ImageVector get() = MaterialIcons.Rounded.ContentCopy
        val Cpu: ImageVector get() = MaterialIcons.Rounded.Memory
        val DataObject: ImageVector get() = MaterialIcons.Rounded.DataObject
        val DataUsage: ImageVector get() = MaterialIcons.Rounded.DataUsage
        val Delete: ImageVector get() = MaterialIcons.Rounded.Delete
        val Description: ImageVector get() = MaterialIcons.Rounded.Description
        val Devices: ImageVector get() = MaterialIcons.Rounded.Devices
        val Dns: ImageVector get() = MaterialIcons.Rounded.Dns
        val DoneAll: ImageVector get() = MaterialIcons.Rounded.DoneAll
        val DragIndicator: ImageVector get() = MaterialIcons.Rounded.DragIndicator
        val Edit: ImageVector get() = MaterialIcons.Rounded.Edit
        val EditNote: ImageVector get() = MaterialIcons.Rounded.EditNote
        val ExpandMore: ImageVector get() = MaterialIcons.Rounded.ExpandMore
        val FileDownload: ImageVector get() = MaterialIcons.Rounded.FileDownload
        val FileUpload: ImageVector get() = MaterialIcons.Rounded.FileUpload
        val FilterAlt: ImageVector get() = MaterialIcons.Rounded.FilterAlt
        val Folder: ImageVector get() = MaterialIcons.Rounded.Folder
        val FolderOpen: ImageVector get() = MaterialIcons.Rounded.FolderOpen
        val History: ImageVector get() = MaterialIcons.Rounded.History
        val Home: ImageVector get() = MaterialIcons.Rounded.Home
        val HomeWork: ImageVector get() = MaterialIcons.Rounded.HomeWork
        val Http: ImageVector get() = MaterialIcons.Rounded.Http
        val Hub: ImageVector get() = MaterialIcons.Rounded.Hub
        val Info: ImageVector get() = MaterialIcons.Rounded.Info
        val Lan: ImageVector get() = MaterialIcons.Rounded.Lan
        val Language: ImageVector get() = MaterialIcons.Rounded.Language
        val Link: ImageVector get() = MaterialIcons.Rounded.Link
        val LinkOff: ImageVector get() = MaterialIcons.Rounded.LinkOff
        val Lock: ImageVector get() = MaterialIcons.Rounded.Lock
        val Memory: ImageVector get() = MaterialIcons.Rounded.Memory
        val MoreVert: ImageVector get() = MaterialIcons.Rounded.MoreVert
        val MyLocation: ImageVector get() = MaterialIcons.Rounded.MyLocation
        val Notifications: ImageVector get() = MaterialIcons.Rounded.Notifications
        val Palette: ImageVector get() = MaterialIcons.Rounded.Palette
        val Pause: ImageVector get() = MaterialIcons.Rounded.Pause
        val PictureInPictureAlt: ImageVector get() = MaterialIcons.Rounded.PictureInPictureAlt
        val PlayArrow: ImageVector get() = MaterialIcons.Rounded.PlayArrow
        val Policy: ImageVector get() = MaterialIcons.Rounded.Policy
        val PowerSettingsNew: ImageVector get() = MaterialIcons.Rounded.PowerSettingsNew
        val Public: ImageVector get() = MaterialIcons.Rounded.Public
        val PublicOff: ImageVector get() = MaterialIcons.Rounded.PublicOff
        val QrCodeScanner: ImageVector get() = MaterialIcons.Rounded.QrCodeScanner
        val Ram: ImageVector by lazy {
            ImageVector.Builder("Ram", 24.dp, 24.dp, 24f, 24f)
                .addPath(
                    pathData = PathParser().parsePathString(
                        "M4,6H20Q22,6 22,8V16Q22,17 21,17H20V19H18V17H15V19H13V17" +
                            "H11V19H9V17H6V19H4V17H3Q2,17 2,16V8Q2,6 4,6Z" +
                            "M5,9H8V14H5Z M10.5,9H13.5V14H10.5Z M16,9H19V14H16Z",
                    ).toNodes(),
                    pathFillType = PathFillType.EvenOdd,
                    fill = SolidColor(Color.Black),
                )
                .build()
        }
        val Refresh: ImageVector get() = MaterialIcons.Rounded.Refresh
        val Route: ImageVector get() = MaterialIcons.Rounded.Route
        val Router: ImageVector get() = MaterialIcons.Rounded.Router
        val Save: ImageVector get() = MaterialIcons.Rounded.Save
        val Search: ImageVector get() = MaterialIcons.Rounded.Search
        val Security: ImageVector get() = MaterialIcons.Rounded.Security
        val Settings: ImageVector get() = MaterialIcons.Rounded.Settings
        val SettingsEthernet: ImageVector get() = MaterialIcons.Rounded.SettingsEthernet
        val SettingsInputComponent: ImageVector get() = MaterialIcons.Rounded.SettingsInputComponent
        val Smartphone: ImageVector get() = MaterialIcons.Rounded.Smartphone
        val Speed: ImageVector get() = MaterialIcons.Rounded.Speed
        val Storage: ImageVector get() = MaterialIcons.Rounded.Storage
        val SwapHoriz: ImageVector get() = MaterialIcons.Rounded.SwapHoriz
        val Sync: ImageVector get() = MaterialIcons.Rounded.Sync
        val Tailscale: ImageVector by lazy {
            ImageVector.Builder("Tailscale", 24.dp, 24.dp, 24f, 24f).apply {
                val dot = SolidColor(Color.Black)
                for (row in 0..2) for (column in 0..2) {
                    val emphasized = row == 1 || (row == 2 && column == 1)
                    path(fill = dot, fillAlpha = if (emphasized) 1f else 0.34f) {
                        moveTo(5f + column * 7f - 2.7f, 5f + row * 7f)
                        arcToRelative(2.7f, 2.7f, 0f, false, true, 5.4f, 0f)
                        arcToRelative(2.7f, 2.7f, 0f, false, true, -5.4f, 0f)
                        close()
                    }
                }
            }.build()
        }
        val Terminal: ImageVector get() = MaterialIcons.Rounded.Terminal
        val TravelExplore: ImageVector get() = MaterialIcons.Rounded.TravelExplore
        val Tune: ImageVector get() = MaterialIcons.Rounded.Tune
        val UTurnLeft: ImageVector get() = MaterialIcons.Rounded.UTurnLeft
        val Usb: ImageVector get() = MaterialIcons.Rounded.Usb
        val ViewAgenda: ImageVector get() = MaterialIcons.Rounded.ViewAgenda
        val ViewModule: ImageVector get() = MaterialIcons.Rounded.ViewModule
        val Visibility: ImageVector get() = MaterialIcons.Rounded.Visibility
        val VpnLock: ImageVector get() = MaterialIcons.Rounded.VpnLock
        val Warning: ImageVector get() = MaterialIcons.Rounded.Warning
        val Wifi: ImageVector get() = MaterialIcons.Rounded.Wifi
        val Widgets: ImageVector get() = MaterialIcons.Rounded.Widgets
    }

    object AutoMirrored {
        object Rounded {
            val AltRoute: ImageVector get() = MaterialIcons.AutoMirrored.Rounded.AltRoute
            val ArrowBack: ImageVector get() = MaterialIcons.AutoMirrored.Rounded.ArrowBack
            val Article: ImageVector get() = MaterialIcons.AutoMirrored.Rounded.Article
            val Help: ImageVector get() = MaterialIcons.AutoMirrored.Rounded.Help
            val KeyboardArrowRight: ImageVector get() = MaterialIcons.AutoMirrored.Rounded.KeyboardArrowRight
            val OpenInNew: ImageVector get() = MaterialIcons.AutoMirrored.Rounded.OpenInNew
            val CompareArrows: ImageVector get() = MaterialIcons.AutoMirrored.Rounded.CompareArrows
            val Send: ImageVector get() = MaterialIcons.AutoMirrored.Rounded.Send
            val Sort: ImageVector get() = MaterialIcons.AutoMirrored.Rounded.Sort
        }
    }
}
