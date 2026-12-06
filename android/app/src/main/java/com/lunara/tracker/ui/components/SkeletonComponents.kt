package com.lunara.tracker.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.lunara.tracker.ui.theme.LunaraColors

@Composable
fun shimmerBrush(
    baseColor: Color = LunaraColors.SurfaceSubtle,
    highlightColor: Color = LunaraColors.OutlineSoft.copy(alpha = 0.7f)
): Brush {
    val transition = rememberInfiniteTransition(label = "lunara_shimmer")
    val translateAnim by transition.animateFloat(
        initialValue = -400f,
        targetValue = 1200f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1350, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmer_offset"
    )
    return Brush.linearGradient(
        colors = listOf(baseColor, highlightColor, baseColor),
        start = Offset(translateAnim, 0f),
        end = Offset(translateAnim + 420f, 180f)
    )
}

@Composable
fun TodaySkeletonView(modifier: Modifier = Modifier) {
    val brush = shimmerBrush()

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(LunaraColors.MoonCream),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
        userScrollEnabled = false
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SkeletonBlock(modifier = Modifier.width(120.dp).height(24.dp), brush = brush)
                    SkeletonBlock(modifier = Modifier.width(160.dp).height(14.dp), brush = brush)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SkeletonCircle(size = 34.dp, brush = brush)
                    SkeletonCircle(size = 34.dp, brush = brush)
                }
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = LunaraColors.SurfaceWhite),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
            ) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SkeletonBlock(modifier = Modifier.width(130.dp).height(14.dp), brush = brush)
                    SkeletonBlock(modifier = Modifier.width(190.dp).height(30.dp), brush = brush)
                    SkeletonBlock(modifier = Modifier.fillMaxWidth(0.72f).height(16.dp), brush = brush)
                    Spacer(modifier = Modifier.height(2.dp))
                    SkeletonBlock(modifier = Modifier.fillMaxWidth(0.9f).height(13.dp), brush = brush)
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SkeletonBlock(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    cornerRadius = 24,
                    brush = brush
                )
                SkeletonBlock(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    cornerRadius = 24,
                    brush = brush
                )
            }
        }

        item {
            SkeletonBlock(modifier = Modifier.width(150.dp).height(20.dp), brush = brush)
        }

        items(3) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = LunaraColors.SurfaceWhite),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        SkeletonBlock(modifier = Modifier.width(120.dp).height(16.dp), brush = brush)
                        SkeletonBlock(modifier = Modifier.width(170.dp).height(13.dp), brush = brush)
                    }
                    SkeletonCircle(size = 24.dp, brush = brush)
                }
            }
        }
    }
}

@Composable
fun CalendarSkeletonView(modifier: Modifier = Modifier) {
    val brush = shimmerBrush()

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(LunaraColors.MoonCream),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
        userScrollEnabled = false
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SkeletonBlock(modifier = Modifier.width(110.dp).height(26.dp), brush = brush)
                SkeletonBlock(modifier = Modifier.width(64.dp).height(22.dp), cornerRadius = 11, brush = brush)
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = LunaraColors.SurfaceWhite),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SkeletonCircle(size = 30.dp, brush = brush)
                        SkeletonBlock(modifier = Modifier.width(140.dp).height(20.dp), brush = brush)
                        SkeletonCircle(size = 30.dp, brush = brush)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        repeat(7) {
                            Box(
                                modifier = Modifier.weight(1f),
                                contentAlignment = Alignment.Center
                            ) {
                                SkeletonBlock(modifier = Modifier.width(14.dp).height(12.dp), brush = brush)
                            }
                        }
                    }

                    repeat(5) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            repeat(7) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .aspectRatio(1f)
                                        .clip(CircleShape)
                                        .background(brush)
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = LunaraColors.SurfaceWhite),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SkeletonBlock(modifier = Modifier.width(180.dp).height(20.dp), brush = brush)
                        SkeletonBlock(modifier = Modifier.width(88.dp).height(24.dp), cornerRadius = 12, brush = brush)
                    }
                    SkeletonBlock(modifier = Modifier.fillMaxWidth(0.85f).height(14.dp), brush = brush)
                    SkeletonBlock(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp),
                        cornerRadius = 22,
                        brush = brush
                    )
                }
            }
        }
    }
}

@Composable
fun HoroscopeSkeletonCard(modifier: Modifier = Modifier) {
    val brush = shimmerBrush()

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = LunaraColors.SurfaceWhite),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SkeletonBlock(modifier = Modifier.width(150.dp).height(20.dp), brush = brush)
                SkeletonBlock(modifier = Modifier.width(76.dp).height(24.dp), cornerRadius = 12, brush = brush)
            }
            SkeletonBlock(modifier = Modifier.fillMaxWidth().height(14.dp), brush = brush)
            SkeletonBlock(modifier = Modifier.fillMaxWidth(0.92f).height(14.dp), brush = brush)
            SkeletonBlock(modifier = Modifier.fillMaxWidth(0.68f).height(14.dp), brush = brush)
        }
    }
}

@Composable
private fun SkeletonBlock(
    modifier: Modifier,
    brush: Brush,
    cornerRadius: Int = 8
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(cornerRadius.dp))
            .background(brush)
    )
}

@Composable
private fun SkeletonCircle(
    size: androidx.compose.ui.unit.Dp,
    brush: Brush
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(brush)
    )
}
