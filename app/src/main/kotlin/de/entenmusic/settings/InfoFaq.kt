/*
 * EntenMusic
 * Copyright (C) 2026 EntenMusic contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package de.entenmusic.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.entenmusic.R

private class InfoLink(val label: Int, val url: String)

private class InfoEntry(
    val title: Int,
    val why: Int,
    val how: Int,
    val cost: Int,
    val links: List<InfoLink>,
    /** Whether the app can lead through getting this key. */
    val assistant: Boolean = false,
    /** The heading over the steps, for topics that are no key. */
    val howLabel: Int = R.string.info_label_how,
    /** Whether a button leads to the import of a CSV file. */
    val csvImport: Boolean = false,
)

private val ENTRIES = listOf(
    InfoEntry(
        R.string.info_gemini_title, R.string.info_gemini_why, R.string.info_gemini_how, R.string.info_gemini_cost,
        listOf(InfoLink(R.string.info_gemini_link, "https://aistudio.google.com/apikey")),
    ),
    InfoEntry(
        R.string.info_lb_title, R.string.info_lb_why, R.string.info_lb_how, R.string.info_lb_cost,
        listOf(
            InfoLink(R.string.info_lb_link, "https://listenbrainz.org/login/"),
            InfoLink(R.string.info_lb_link2, "https://listenbrainz.org/settings/"),
            InfoLink(R.string.info_lb_link3, "https://musicbrainz.org/register"),
        ),
        assistant = true,
    ),
    InfoEntry(
        R.string.info_dc_title, R.string.info_dc_why, R.string.info_dc_how, R.string.info_dc_cost,
        listOf(InfoLink(R.string.info_dc_link, "https://discord.com/")),
    ),
    InfoEntry(
        R.string.info_sub_title, R.string.info_sub_why, R.string.info_sub_how, R.string.info_sub_cost,
        listOf(
            InfoLink(R.string.info_sub_link, "https://www.navidrome.org/"),
            InfoLink(R.string.info_sub_link2, "https://opensubsonic.netlify.app/"),
        ),
    ),
    InfoEntry(
        R.string.info_sp_title, R.string.info_sp_why, R.string.info_sp_how, R.string.info_sp_cost,
        listOf(
            InfoLink(R.string.info_sp_link, "https://exportify.net/"),
            InfoLink(R.string.info_sp_link2, "https://www.tunemymusic.com/transfer/spotify-to-file"),
            InfoLink(R.string.info_sp_link3, "https://www.chosic.com/spotify-playlist-exporter/"),
        ),
        howLabel = R.string.info_sp_how_label,
        csvImport = true,
    ),
    InfoEntry(R.string.info_bk_title, R.string.info_bk_why, R.string.info_bk_how, R.string.info_bk_cost, emptyList()),
)

/** The info topic of the app settings: why each key or login is needed, what it unlocks, how to get it. */
@Composable
internal fun InfoFaq() {
    Text(stringResource(R.string.info_intro), style = MaterialTheme.typography.bodyMedium)
    ENTRIES.filter { it.title != R.string.info_dc_title || de.entenmusic.discord.DiscordPresence.AVAILABLE }
        .forEach { InfoItem(it) }
}

@Composable
private fun InfoItem(entry: InfoEntry) {
    var open by rememberSaveable(entry.title) { mutableStateOf(false) }
    val links = LocalUriHandler.current
    HorizontalDivider()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable { open = !open }
            .padding(vertical = 8.dp),
    ) {
        Text(
            stringResource(entry.title),
            style = MaterialTheme.typography.titleSmall,
            color = if (open) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        Text(if (open) "-" else "+", style = MaterialTheme.typography.titleMedium)
    }
    if (!open) return
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Part(R.string.info_label_why, entry.why)
        Part(entry.howLabel, entry.how)
        Part(R.string.info_label_cost, entry.cost)
        if (entry.assistant) {
            Button(
                onClick = { de.entenmusic.ScreenRequests.flow.tryEmit(de.entenmusic.Screen.LB_ASSISTANT) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.lbw_start))
            }
        }
        entry.links.forEach { link ->
            OutlinedButton(onClick = { links.openUri(link.url) }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(link.label))
            }
        }
        // After the links: first the file is made, then it is brought in
        if (entry.csvImport) {
            Button(
                onClick = { de.entenmusic.ScreenRequests.flow.tryEmit(de.entenmusic.Screen.IMPORT) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.info_sp_import))
            }
        }
    }
}

@Composable
private fun Part(label: Int, text: Int) {
    Text(stringResource(label), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
    Text(stringResource(text), style = MaterialTheme.typography.bodyMedium)
}
