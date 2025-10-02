package com.feraxhp.tlr.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.feraxhp.tlr.data.entities.Transaction
import com.feraxhp.tlr.reader.ReadTransaction


@Composable
fun Transaction(transaction: List<ReadTransaction>) {
    //Text("Transactions")
    LazyColumn {
        items(transaction) { transaction ->
            Column {
                Text(transaction.datetime.toString())
                Text(transaction.type.label)
                Text(transaction.finalBalance.toString())
                Text(transaction.cost.toString())
            }
        }
    }
}
