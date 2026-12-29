package com.kmerhosting.app.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** Built once, at its first use. */
internal fun carbon(name: String, size: Float, evenOdd: Boolean, path: String) = lazy(LazyThreadSafetyMode.NONE) {
    ImageVector.Builder(name, size.dp, size.dp, size, size)
        .addPath(addPathNodes(path), if (evenOdd) PathFillType.EvenOdd else PathFillType.NonZero, fill = SolidColor(Color.Black))
        .build()
}
