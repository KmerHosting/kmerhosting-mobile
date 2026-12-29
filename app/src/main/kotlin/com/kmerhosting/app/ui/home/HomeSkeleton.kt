package com.kmerhosting.app.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kmerhosting.app.ui.components.Panel
import com.kmerhosting.app.ui.components.Rows
import com.kmerhosting.app.ui.components.Skeleton
import com.kmerhosting.app.ui.components.SkeletonItem

/** Same sizes as the content: nothing moves when it arrives. */
@Composable
internal fun HomeSkeleton() {
    Column(Modifier.height(48.dp), Arrangement.SpaceEvenly) {
        Skeleton(Modifier.size(168.dp, 22.dp))
        Skeleton(Modifier.size(132.dp, 12.dp))
    }
    Panel(Modifier.height(102.dp)) {
        Row {
            Skeleton(Modifier.size(20.dp), CircleShape)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Bar(.88f, 14, 3)
                Bar(.64f, 12, 12)
                Bar(.36f, 12, 16)
            }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        repeat(2) {
            Panel(Modifier.weight(1f).height(80.dp)) {
                Bar(.78f, 10, 3)
                Bar(.52f, 20, 12)
            }
        }
    }
    Column {
        Box(Modifier.height(22.dp), Alignment.Center) { Skeleton(Modifier.size(104.dp, 16.dp)) }
        Spacer(Modifier.height(8.dp))
        SkeletonRows(listOf(.58f to .38f, .64f to .46f, .60f to .34f, .62f to .40f))
    }
}

@Composable
private fun Bar(width: Float, height: Int, above: Int) = Skeleton(Modifier.padding(top = above.dp).fillMaxWidth(width).height(height.dp))

/** Services on their way: the widths of the name and of the detail. */
@Composable
internal fun SkeletonRows(widths: List<Pair<Float, Float>>) = Rows(widths) { (name, detail) ->
    Box(Modifier.padding(horizontal = 16.dp)) { SkeletonItem(name, detail) }
}
