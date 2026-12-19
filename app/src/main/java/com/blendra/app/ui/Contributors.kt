package com.blendra.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.blendra.app.R

@Composable
private fun Person(photo: Int, name: String, handle: String?, role: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(BlenderColors.Panel)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            painter = painterResource(photo),
            contentDescription = name,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(64.dp).clip(CircleShape).border(2.dp, BlenderColors.Accent, CircleShape),
        )
        Spacer(Modifier.width(14.dp))
        Column {
            Text(name, color = BlenderColors.Text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            if (handle != null) Text(handle, color = BlenderColors.Accent, fontSize = 12.sp)
            Text(role, color = BlenderColors.TextDim, fontSize = 13.sp)
        }
    }
}

/** The people behind Blendra. */
@Composable
fun ContributorsDialog(onClose: () -> Unit) {
    val h = homeTextFor(LocalStrings.current)
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier
                .width(460.dp)
                .clip(RoundedCornerShape(14.dp))
                .border(1.dp, BlenderColors.Border, RoundedCornerShape(14.dp))
                .background(BlenderColors.Header)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(h.contributors, color = BlenderColors.Text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Person(R.drawable.contributor_langit, "Langit", "BigDreamSmallDih", h.roleOwner)
            Person(R.drawable.contributor_claude, "Claude", "Anthropic", h.roleProgrammer)
            Spacer(Modifier.height(2.dp))
            Text(h.madeBy, color = BlenderColors.TextDim, fontSize = 12.sp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onClose) { Text(LocalStrings.current.close) }
            }
        }
    }
}
