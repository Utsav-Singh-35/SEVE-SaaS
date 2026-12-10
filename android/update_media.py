import codecs
import re

path = r"d:\Andoid-APP-SEVE\seve-phase1\app\src\main\kotlin\com\seve\app\ui\media\MediaScreen.kt"

with codecs.open(path, 'r', 'utf-8') as f:
    content = f.read().replace('\r\n', '\n')

imports_to_add = """import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.decode.VideoFrameDecoder
import androidx.compose.material.icons.filled.Check
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.border
import androidx.compose.foundation.aspectRatio
"""

content = content.replace("import androidx.compose.foundation.layout.*", imports_to_add + "import androidx.compose.foundation.layout.*")

old_videos_section = """                        items(items = videoFiles, key = { it.id }) { file ->
                            MediaFileCard(
                                file = file,
                                isSelected = selectedFiles.contains(file),
                                onSelect = { viewModel.toggleSelection(file) }
                            )
                        }"""

new_videos_section = """                        items(items = videoFiles.chunked(2), key = { it.first().id }) { rowFiles ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                for (file in rowFiles) {
                                    Box(modifier = Modifier.weight(1f)) {
                                        VideoGridItem(
                                            file = file,
                                            isSelected = selectedFiles.contains(file),
                                            onSelect = { viewModel.toggleSelection(file) }
                                        )
                                    }
                                }
                                if (rowFiles.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }"""

content = content.replace(old_videos_section, new_videos_section)

grid_item_code = """
@Composable
fun VideoGridItem(
    file: MediaFile,
    isSelected: Boolean,
    onSelect: () -> Unit
) {
    val context = LocalContext.current
    
    // Consistent dummy mock properties based on id for demonstration to match Stitch aesthetic
    val durationStr = String.format("%02d:%02d", (file.id % 20) + 1, file.id % 60)
    val resStr = if (file.id % 2 == 0L) "4K UHD" else "1080p"
    
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onSelect() }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(8.dp))
                .border(
                    width = if (isSelected) 1.5.dp else 1.dp,
                    color = if (isSelected) Color(0xFFFF5252) else Color(0xFF222222),
                    shape = RoundedCornerShape(8.dp)
                )
        ) {
            // Internal content Box scaled and overlaid
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(Uri.parse("file://${file.path}"))
                    .decoderFactory { result, options, _ ->
                        VideoFrameDecoder(result.source, options)
                    }
                    .build(),
                contentDescription = file.name,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
            
            // Checkbox overlay at TopStart
            Box(
                modifier = Modifier
                    .padding(8.dp)
                    .align(Alignment.TopStart)
                    .size(24.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (isSelected) Color(0xFFFF5252).copy(alpha = 0.9f) else Color(0xFF111111).copy(alpha = 0.5f))
                    .border(1.dp, if (isSelected) Color.Transparent else Color.White.copy(alpha=0.2f), RoundedCornerShape(4.dp)),
                contentAlignment = Alignment.Center
            ) {
                if (isSelected) {
                    Icon(Icons.Default.Check, contentDescription = null, tint = Color.Black, modifier = Modifier.size(16.dp))
                }
            }
            
            // Duration badge at BottomEnd
            Box(
                modifier = Modifier
                    .padding(8.dp)
                    .align(Alignment.BottomEnd)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color.Black.copy(alpha = 0.8f))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                 Text(text = durationStr, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }
        
        Spacer(modifier = Modifier.height(8.dp))
        
        Text(
            text = file.name,
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = "${file.getSizeFormatted()} • $resStr",
            color = Color(0xFFFFD180), // Light orange
            fontSize = 11.sp,
            maxLines = 1
        )
    }
}
"""

content = content + "\n\n" + grid_item_code

with codecs.open(path, 'w', 'utf-8') as f:
    f.write(content)
print("Done")
