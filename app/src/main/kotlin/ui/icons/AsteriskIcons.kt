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
import androidx.compose.material.icons.rounded.AutoAwesome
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
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DataObject
import androidx.compose.material.icons.rounded.DataUsage
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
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
import androidx.compose.material.icons.rounded.GridView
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
import androidx.compose.material.icons.rounded.SortByAlpha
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
import androidx.compose.material.icons.rounded.ViewColumn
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
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.Icons as MaterialIcons

/** Central ownership point for the app's Material/Google icon language. */
internal object AsteriskIcons {
    object Rounded {
        val AccountTree: ImageVector = MaterialIcons.Rounded.AccountTree
        val Add: ImageVector = MaterialIcons.Rounded.Add
        val Apps: ImageVector = MaterialIcons.Rounded.Apps
        val ArrowDownward: ImageVector = MaterialIcons.Rounded.ArrowDownward
        val ArrowUpward: ImageVector = MaterialIcons.Rounded.ArrowUpward
        val AutoFixHigh: ImageVector = MaterialIcons.Rounded.AutoFixHigh
        val AutoAwesome: ImageVector = MaterialIcons.Rounded.AutoAwesome
        val Bedtime: ImageVector = MaterialIcons.Rounded.Bedtime
        val Block: ImageVector = MaterialIcons.Rounded.Block
        val Bluetooth: ImageVector = MaterialIcons.Rounded.Bluetooth
        val BugReport: ImageVector = MaterialIcons.Rounded.BugReport
        val Cable: ImageVector = MaterialIcons.Rounded.Cable
        val CellTower: ImageVector = MaterialIcons.Rounded.CellTower
        val Check: ImageVector = MaterialIcons.Rounded.Check
        val CheckCircle: ImageVector = MaterialIcons.Rounded.CheckCircle
        val ChevronLeft: ImageVector = MaterialIcons.Rounded.ChevronLeft
        val ChevronRight: ImageVector = MaterialIcons.Rounded.ChevronRight
        val Clear: ImageVector = MaterialIcons.Rounded.Clear
        val Remove: ImageVector = MaterialIcons.Rounded.Remove
        val Close: ImageVector = MaterialIcons.Rounded.Close
        val CloudSync: ImageVector = MaterialIcons.Rounded.CloudSync
        val Code: ImageVector = MaterialIcons.Rounded.Code
        val ContentCopy: ImageVector = MaterialIcons.Rounded.ContentCopy
        val Cpu: ImageVector = MaterialIcons.Rounded.Memory
        val DataObject: ImageVector = MaterialIcons.Rounded.DataObject
        val DataUsage: ImageVector = MaterialIcons.Rounded.DataUsage
        val Delete: ImageVector = MaterialIcons.Rounded.Delete
        val Description: ImageVector = MaterialIcons.Rounded.Description
        val Dns: ImageVector = MaterialIcons.Rounded.Dns
        val DoneAll: ImageVector = MaterialIcons.Rounded.DoneAll
        val DragIndicator: ImageVector = MaterialIcons.Rounded.DragIndicator
        val Edit: ImageVector = MaterialIcons.Rounded.Edit
        val EditNote: ImageVector = MaterialIcons.Rounded.EditNote
        val ExpandMore: ImageVector = MaterialIcons.Rounded.ExpandMore
        val FileDownload: ImageVector = MaterialIcons.Rounded.FileDownload
        val FileUpload: ImageVector = MaterialIcons.Rounded.FileUpload
        val FilterAlt: ImageVector = MaterialIcons.Rounded.FilterAlt
        val Folder: ImageVector = MaterialIcons.Rounded.Folder
        val FolderOpen: ImageVector = MaterialIcons.Rounded.FolderOpen
        val GridView: ImageVector = MaterialIcons.Rounded.GridView
        val History: ImageVector = MaterialIcons.Rounded.History
        val Home: ImageVector = MaterialIcons.Rounded.Home
        val HomeWork: ImageVector = MaterialIcons.Rounded.HomeWork
        val Http: ImageVector = MaterialIcons.Rounded.Http
        val Hub: ImageVector = MaterialIcons.Rounded.Hub
        val Info: ImageVector = MaterialIcons.Rounded.Info
        val Lan: ImageVector = MaterialIcons.Rounded.Lan
        val Language: ImageVector = MaterialIcons.Rounded.Language
        val Link: ImageVector = MaterialIcons.Rounded.Link
        val LinkOff: ImageVector = MaterialIcons.Rounded.LinkOff
        val Lock: ImageVector = MaterialIcons.Rounded.Lock
        val Memory: ImageVector = MaterialIcons.Rounded.Memory
        val MoreVert: ImageVector = MaterialIcons.Rounded.MoreVert
        val MyLocation: ImageVector = MaterialIcons.Rounded.MyLocation
        val Notifications: ImageVector = MaterialIcons.Rounded.Notifications
        val Palette: ImageVector = MaterialIcons.Rounded.Palette
        val Pause: ImageVector = MaterialIcons.Rounded.Pause
        val PictureInPictureAlt: ImageVector = MaterialIcons.Rounded.PictureInPictureAlt
        val PlayArrow: ImageVector = MaterialIcons.Rounded.PlayArrow
        val Policy: ImageVector = MaterialIcons.Rounded.Policy
        val PowerSettingsNew: ImageVector = MaterialIcons.Rounded.PowerSettingsNew
        val Public: ImageVector = MaterialIcons.Rounded.Public
        val PublicOff: ImageVector = MaterialIcons.Rounded.PublicOff
        val QrCodeScanner: ImageVector = MaterialIcons.Rounded.QrCodeScanner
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
        val Refresh: ImageVector = MaterialIcons.Rounded.Refresh
        val Route: ImageVector = MaterialIcons.Rounded.Route
        val Router: ImageVector = MaterialIcons.Rounded.Router
        val Save: ImageVector = MaterialIcons.Rounded.Save
        val Search: ImageVector = MaterialIcons.Rounded.Search
        val Security: ImageVector = MaterialIcons.Rounded.Security
        val Settings: ImageVector = MaterialIcons.Rounded.Settings
        val SettingsEthernet: ImageVector = MaterialIcons.Rounded.SettingsEthernet
        val SettingsInputComponent: ImageVector = MaterialIcons.Rounded.SettingsInputComponent
        val SortByAlpha: ImageVector = MaterialIcons.Rounded.SortByAlpha
        val Speed: ImageVector = MaterialIcons.Rounded.Speed
        val Storage: ImageVector = MaterialIcons.Rounded.Storage
        val SwapHoriz: ImageVector = MaterialIcons.Rounded.SwapHoriz
        val Sync: ImageVector = MaterialIcons.Rounded.Sync
        val Terminal: ImageVector = MaterialIcons.Rounded.Terminal
        val TravelExplore: ImageVector = MaterialIcons.Rounded.TravelExplore
        val Tune: ImageVector = MaterialIcons.Rounded.Tune
        val UTurnLeft: ImageVector = MaterialIcons.Rounded.UTurnLeft
        val Usb: ImageVector = MaterialIcons.Rounded.Usb
        val ViewAgenda: ImageVector = MaterialIcons.Rounded.ViewAgenda
        val ViewColumn: ImageVector = MaterialIcons.Rounded.ViewColumn
        val ViewModule: ImageVector = MaterialIcons.Rounded.ViewModule
        val Visibility: ImageVector = MaterialIcons.Rounded.Visibility
        val VpnLock: ImageVector = MaterialIcons.Rounded.VpnLock
        val Warning: ImageVector = MaterialIcons.Rounded.Warning
        val Wifi: ImageVector = MaterialIcons.Rounded.Wifi
        val Widgets: ImageVector = MaterialIcons.Rounded.Widgets
    }

    object AutoMirrored {
        object Rounded {
            val AltRoute: ImageVector = MaterialIcons.AutoMirrored.Rounded.AltRoute
            val ArrowBack: ImageVector = MaterialIcons.AutoMirrored.Rounded.ArrowBack
            val Article: ImageVector = MaterialIcons.AutoMirrored.Rounded.Article
            val Help: ImageVector = MaterialIcons.AutoMirrored.Rounded.Help
            val KeyboardArrowRight: ImageVector = MaterialIcons.AutoMirrored.Rounded.KeyboardArrowRight
            val OpenInNew: ImageVector = MaterialIcons.AutoMirrored.Rounded.OpenInNew
            val CompareArrows: ImageVector = MaterialIcons.AutoMirrored.Rounded.CompareArrows
            val Send: ImageVector = MaterialIcons.AutoMirrored.Rounded.Send
            val Sort: ImageVector = MaterialIcons.AutoMirrored.Rounded.Sort
        }
    }
}
