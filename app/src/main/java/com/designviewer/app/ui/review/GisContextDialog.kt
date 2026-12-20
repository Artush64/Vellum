package com.designviewer.app.ui.review

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.designviewer.app.model.GeoCrs
import com.designviewer.app.model.GeoReferenceMath
import com.designviewer.app.parser.GeoOverlayLayer
import com.designviewer.app.ui.components.DvAnimatedDialogSurface
import com.designviewer.app.ui.components.DvChip
import com.designviewer.app.ui.components.DvIconButton
import com.designviewer.app.ui.components.DvIconButtonSize
import com.designviewer.app.ui.components.DvSegmented
import com.designviewer.app.ui.components.DvTextButton
import com.designviewer.app.ui.i18n.LocalStrings
import com.designviewer.app.ui.theme.DvShapes
import com.designviewer.app.ui.theme.DvType
import com.designviewer.app.ui.theme.LocalDvColors
import java.util.Locale

@Composable
fun GisContextDialog(
    activeCrs: GeoCrs,
    geoLayer: GeoOverlayLayer?,
    showGeoOverlay: Boolean,
    lastSampledLonLat: Pair<Double, Double>?,
    hasAffineTransform: Boolean,
    onSelectCrs: (GeoCrs) -> Unit,
    onToggleOverlay: () -> Unit,
    onImportGeoFile: () -> Unit,
    onSetDefaultNlGeoref: () -> Unit,
    onExportGeoJson: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalDvColors.current
    val strings = LocalStrings.current

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        DvAnimatedDialogSurface(
            modifier = Modifier
                .padding(24.dp)
                .widthIn(min = 360.dp, max = 560.dp)
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(text = strings.gisOverlayTitle, color = colors.text, style = DvType.title)
                    DvIconButton(
                        icon = Icons.Default.Close,
                        contentDescription = strings.close,
                        size = DvIconButtonSize.COMPACT,
                        onClick = onDismiss
                    )
                }

                DvSegmented(
                    options = listOf(
                        GeoCrs.WGS84 to "WGS84",
                        GeoCrs.RD_NEW to "RD New",
                        GeoCrs.WEB_MERCATOR to "3857"
                    ),
                    selected = activeCrs,
                    onSelect = onSelectCrs,
                    equalWidth = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(DvShapes.card)
                        .background(colors.soft)
                        .padding(14.dp)
                ) {
                    Text(
                        text = geoLayer?.let { "${it.name} · ${it.features.size} features (${it.crs.epsg})" }
                            ?: "No GeoJSON / GeoPackage loaded",
                        color = colors.text,
                        style = DvType.bodyMedium
                    )
                    if (lastSampledLonLat != null) {
                        val (lon, lat) = lastSampledLonLat
                        val coordText = when (activeCrs) {
                            GeoCrs.WGS84 -> String.format(Locale.US, "Lat %.5f, Lon %.5f", lat, lon)
                            GeoCrs.RD_NEW -> {
                                val (rx, ry) = GeoReferenceMath.wgs84ToRdNew(lat, lon)
                                String.format(Locale.US, "RD X %.1f, Y %.1f m", rx, ry)
                            }
                            GeoCrs.WEB_MERCATOR -> {
                                val (mx, my) = GeoReferenceMath.wgs84ToWebMercator(lat, lon)
                                String.format(Locale.US, "X %.1f, Y %.1f m", mx, my)
                            }
                        }
                        Text(text = coordText, color = colors.accent, style = DvType.valueSmall)
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    DvTextButton(
                        text = strings.importGeoFile,
                        leadingIcon = Icons.Default.Public,
                        height = 42.dp,
                        onClick = onImportGeoFile
                    )
                    if (geoLayer != null) {
                        DvChip(
                            label = strings.layers,
                            leadingIcon = Icons.Default.Layers,
                            selected = showGeoOverlay,
                            onClick = onToggleOverlay
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    DvTextButton(
                        text = strings.calibrateGps2Pt,
                        selected = hasAffineTransform,
                        height = 42.dp,
                        onClick = onSetDefaultNlGeoref
                    )
                    DvTextButton(
                        text = strings.exportGeoJson,
                        primary = true,
                        height = 42.dp,
                        onClick = onExportGeoJson
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
            }
        }
    }
}
