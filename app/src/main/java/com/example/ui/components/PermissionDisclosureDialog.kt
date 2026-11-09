package com.baoverung.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/**
 * Hộp thoại Thông Báo Nổi Bật (Prominent In-app Disclosure) tuân thủ 100% Chính Sách Google Play
 * về Quyền Vị trí (Foreground + Background Location), Quản lý tệp (All Files Access), và Camera.
 */
@Composable
fun PermissionDisclosureDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false
        )
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .fillMaxHeight(0.85f),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(
                containerColor = Color(0xFF0F172A) // Dark slate
            ),
            elevation = CardDefaults.cardElevation(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Header Icon
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF065F46).copy(alpha = 0.5f))
                        .border(1.5.dp, Color(0xFF10B981), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Shield,
                        contentDescription = null,
                        tint = Color(0xFF34D399),
                        modifier = Modifier.size(30.dp)
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Title
                Text(
                    text = "BẢO VỆ RỪNG (BVR Field)",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White,
                    letterSpacing = 0.5.sp
                )

                Text(
                    text = "Minh bạch về quyền truy cập & Bảo vệ dữ liệu",
                    fontSize = 12.sp,
                    color = Color(0xFF34D399),
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center
                )

                Text(
                    text = "Để phục vụ các tính năng điều tra ngoại tuyến trong rừng sâu, ứng dụng cần sự đồng ý của bạn cho các quyền dưới đây:",
                    fontSize = 11.5.sp,
                    color = Color(0xFF94A3B8),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 8.dp, bottom = 12.dp)
                )

                HorizontalDivider(color = Color(0xFF334155), thickness = 1.dp)

                // Scrollable Content
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Item 1: Vị trí & Tracklog ngầm nền
                    DisclosureItem(
                        icon = Icons.Default.MyLocation,
                        iconTint = Color(0xFF38BDF8),
                        title = "1. Vị trí & Theo dõi hành trình (GPS & Vị trí chạy ngầm)",
                        badge = "Bắt buộc cho tuần tra",
                        description = "Ứng dụng thu thập dữ liệu vị trí chính xác (GPS) ngay cả khi ứng dụng đang đóng hoặc không sử dụng (khi bạn bật tính năng 'Ghi vết tuần tra Tracklog ngầm nền').\n\n" +
                                "• Mục đích: Định vị trên bản đồ lâm nghiệp VN-2000, kiểm tra ranh giới Tiểu khu - Khoảnh - Lô, tính cự ly tuần tra và đóng dấu tọa độ vào ảnh hiện trường.\n" +
                                "• Cam kết bảo mật: Dữ liệu vị trí chỉ lưu nội bộ trên máy của bạn và đồng bộ về máy cơ quan (nếu bạn bật đồng bộ), tuyệt đối KHÔNG chia sẻ hay bán cho bất kỳ bên thứ ba nào vì mục đích quảng cáo."
                    )

                    // Item 2: Quản lý toàn bộ tệp bản đồ
                    DisclosureItem(
                        icon = Icons.Default.FolderOpen,
                        iconTint = Color(0xFFFBBF24),
                        title = "2. Bản đồ GIS ngoại tuyến & Quản lý tệp tin (All Files Access)",
                        badge = "Cốt lõi cho bản đồ",
                        description = "Các định dạng bản đồ lâm nghiệp chuyên dụng (như MapInfo .TAB cần đi kèm .DAT, .MAP, .ID; Shapefile .SHP cần .DBF, .SHX, .PRJ; AutoCAD .DXF; MicroStation .DGN) bắt buộc phải đọc đồng thời toàn bộ tệp trong cùng thư mục ngoại tuyến.\n\n" +
                                "• Mục đích: Cho phép bạn nạp các gói bản đồ quy hoạch 3 loại rừng và xuất báo cáo Word (.docx), file KML/GPX khi đang làm việc dưới tán rừng già không có sóng mạng.\n" +
                                "• Cam kết: Chỉ truy cập các thư mục bản đồ do bạn lựa chọn, không đọc thông tin cá nhân khác."
                    )

                    // Item 3: Máy ảnh thực địa
                    DisclosureItem(
                        icon = Icons.Default.PhotoCamera,
                        iconTint = Color(0xFFF43F5E),
                        title = "3. Máy ảnh thực địa (Camera)",
                        badge = "Ghi nhận hiện trường",
                        description = "Ứng dụng chỉ mở máy ảnh khi bạn chủ động thao tác chụp.\n\n" +
                                "• Mục đích: Chụp ảnh hiện trường vi phạm, sạt lở thiên tai và quan sát động thực vật quý hiếm; tự động đóng dấu tọa độ VN-2000, hướng la bàn, cao độ, thời gian và tên cán bộ lên ảnh làm chứng cứ pháp lý."
                    )
                }

                HorizontalDivider(color = Color(0xFF334155), thickness = 1.dp)

                Spacer(modifier = Modifier.height(14.dp))

                // Actions: Accept & Later
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onConfirm,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF16A34A)
                        ),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "TÔI HIỂU & TIẾP TỤC",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 13.sp,
                            color = Color.White
                        )
                    }

                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(42.dp),
                        shape = RoundedCornerShape(14.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF475569))
                    ) {
                        Text(
                            text = "Để sau (Dùng tính năng cơ bản)",
                            fontSize = 12.sp,
                            color = Color(0xFF94A3B8),
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DisclosureItem(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    badge: String,
    description: String
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = Color(0xFF1E293B)
        ),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF334155))
    ) {
        Column(
            modifier = Modifier.padding(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(iconTint.copy(alpha = 0.15f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Text(
                        text = badge,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = iconTint
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = description,
                fontSize = 11.5.sp,
                color = Color(0xFFCBD5E1),
                lineHeight = 16.sp
            )
        }
    }
}
