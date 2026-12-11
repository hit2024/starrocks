// Copyright 2021-present StarRocks, Inc. All rights reserved.
//
// Licensed under the Apache License, Version 2.0 (the "License");
// you may not use this file except in compliance with the License.
// You may obtain a copy of the License at
//
//     https://www.apache.org/licenses/LICENSE-2.0
//
// Unless required by applicable law or agreed to in writing, software
// distributed under the License is distributed on an "AS IS" BASIS,
// WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
// See the License for the specific language governing permissions and
// limitations under the License.

package com.starrocks.catalog;

import com.starrocks.planner.BlackHoleTableSink;
import com.starrocks.planner.ConnectorTableSink;
import com.starrocks.planner.DeltaLakeTableSink;
import com.starrocks.planner.HiveTableSink;
import com.starrocks.planner.IcebergDeleteSink;
import com.starrocks.planner.IcebergRowDeltaSink;
import com.starrocks.planner.IcebergTableSink;
import com.starrocks.planner.MysqlTableSink;
import com.starrocks.planner.OlapTableSink;
import com.starrocks.planner.PaimonTableSink;
import com.starrocks.planner.TableFunctionTableSink;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.Set;

import static com.starrocks.catalog.TableWriteTrait.CONNECTOR_FILE_SINK;
import static com.starrocks.catalog.TableWriteTrait.CONNECTOR_SINK_OVERWRITE;
import static com.starrocks.catalog.TableWriteTrait.EXTERNAL_WRITE_TARGET;
import static com.starrocks.catalog.TableWriteTrait.HIVE_STYLE_STATIC_PARTITION;
import static com.starrocks.catalog.TableWriteTrait.INTERNAL_CATALOG_UNSUPPORTED;
import static com.starrocks.catalog.TableWriteTrait.NO_LOAD_TRANSACTION;
import static com.starrocks.catalog.TableWriteTrait.PIPELINE_SINK;
import static com.starrocks.catalog.TableWriteTrait.TABLE_SINK_FRAGMENT;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pins which table types each INSERT-path decision applies to. The expected sets are the table-type lists
 * the planner, analyzer and executor used before the traits existed (hard-coded isIcebergTable() ||
 * isHiveTable() || ... checks), so a change to any set here is a behavior change of INSERT.
 */
public class TableWriteTraitsTest {

    private static Set<TableWriteTrait> traitsOf(Class<? extends Table> clazz) {
        // Olap-like tables declare their traits per class, so no table state is needed.
        return Mockito.mock(clazz, Mockito.CALLS_REAL_METHODS).getWriteTraits();
    }

    private static void assertTraits(Table.TableType type, TableWriteTrait... expected) {
        assertEquals(setOf(expected), new Table(type).getWriteTraits(), type.name());
    }

    private static Set<TableWriteTrait> setOf(TableWriteTrait... traits) {
        return traits.length == 0 ? EnumSet.noneOf(TableWriteTrait.class)
                : EnumSet.copyOf(Arrays.asList(traits));
    }

    @Test
    public void testOlapTable() {
        assertEquals(setOf(PIPELINE_SINK, TABLE_SINK_FRAGMENT), traitsOf(OlapTable.class));
    }

    @Test
    public void testExternalOlapTableInheritsOlapTraits() {
        // ExternalOlapTable has a remote transaction, so it is not NO_LOAD_TRANSACTION.
        assertEquals(setOf(PIPELINE_SINK, TABLE_SINK_FRAGMENT), traitsOf(ExternalOlapTable.class));
    }

    @Test
    public void testMaterializedViewInheritsOlapTraits() {
        assertEquals(setOf(PIPELINE_SINK, TABLE_SINK_FRAGMENT), traitsOf(MaterializedView.class));
    }

    @Test
    public void testMysqlTable() {
        assertTraits(Table.TableType.MYSQL, PIPELINE_SINK);
    }

    @Test
    public void testIcebergTable() {
        assertTraits(Table.TableType.ICEBERG, CONNECTOR_FILE_SINK, PIPELINE_SINK, TABLE_SINK_FRAGMENT,
                HIVE_STYLE_STATIC_PARTITION, EXTERNAL_WRITE_TARGET, CONNECTOR_SINK_OVERWRITE,
                INTERNAL_CATALOG_UNSUPPORTED, NO_LOAD_TRANSACTION);
    }

    @Test
    public void testHiveTable() {
        assertTraits(Table.TableType.HIVE, CONNECTOR_FILE_SINK, PIPELINE_SINK, TABLE_SINK_FRAGMENT,
                HIVE_STYLE_STATIC_PARTITION, EXTERNAL_WRITE_TARGET, CONNECTOR_SINK_OVERWRITE,
                INTERNAL_CATALOG_UNSUPPORTED, NO_LOAD_TRANSACTION);
    }

    @Test
    public void testPaimonTable() {
        // Paimon has its own static partition path and no file sink, so it lacks CONNECTOR_FILE_SINK,
        // HIVE_STYLE_STATIC_PARTITION and INTERNAL_CATALOG_UNSUPPORTED.
        assertTraits(Table.TableType.PAIMON, PIPELINE_SINK, TABLE_SINK_FRAGMENT, EXTERNAL_WRITE_TARGET,
                CONNECTOR_SINK_OVERWRITE, NO_LOAD_TRANSACTION);
    }

    @Test
    public void testDeltaLakeTable() {
        // Appends only: no static partition INSERT and no connector-side INSERT OVERWRITE. A Delta commit is not a
        // StarRocks load transaction.
        assertTraits(Table.TableType.DELTALAKE, CONNECTOR_FILE_SINK, PIPELINE_SINK, TABLE_SINK_FRAGMENT,
                EXTERNAL_WRITE_TARGET, NO_LOAD_TRANSACTION);
    }

    @Test
    public void testTableFunctionTable() {
        assertTraits(Table.TableType.TABLE_FUNCTION, CONNECTOR_FILE_SINK, PIPELINE_SINK, TABLE_SINK_FRAGMENT,
                NO_LOAD_TRANSACTION);
    }

    @Test
    public void testBlackHoleTable() {
        // No TABLE_SINK_FRAGMENT: a black hole sink never got a sink DOP or a per-type fragment flag.
        assertTraits(Table.TableType.BLACKHOLE, PIPELINE_SINK, NO_LOAD_TRANSACTION);
    }

    @Test
    public void testSystemTable() {
        assertTraits(Table.TableType.SCHEMA, NO_LOAD_TRANSACTION);
    }

    @Test
    public void testOtherTypesHaveNoTraits() {
        Set<Table.TableType> withTraits = EnumSet.of(Table.TableType.MYSQL, Table.TableType.ICEBERG,
                Table.TableType.HIVE, Table.TableType.PAIMON, Table.TableType.TABLE_FUNCTION,
                Table.TableType.BLACKHOLE, Table.TableType.SCHEMA, Table.TableType.DELTALAKE);
        for (Table.TableType type : Table.TableType.values()) {
            if (!withTraits.contains(type)) {
                assertTraits(type);
            }
        }
    }

    @Test
    public void testTableWithoutTypeHasNoTraits() {
        assertEquals(setOf(), Mockito.mock(Table.class, Mockito.CALLS_REAL_METHODS).getWriteTraits());
    }

    @Test
    public void testConnectorTableSinks() {
        // The sinks the FragmentInstance table-sink DOP rule applied to before ConnectorTableSink existed.
        assertTrue(ConnectorTableSink.class.isAssignableFrom(IcebergTableSink.class));
        assertTrue(ConnectorTableSink.class.isAssignableFrom(IcebergDeleteSink.class));
        assertTrue(ConnectorTableSink.class.isAssignableFrom(HiveTableSink.class));
        assertTrue(ConnectorTableSink.class.isAssignableFrom(TableFunctionTableSink.class));
        assertTrue(ConnectorTableSink.class.isAssignableFrom(DeltaLakeTableSink.class));

        assertFalse(ConnectorTableSink.class.isAssignableFrom(IcebergRowDeltaSink.class));
        assertFalse(ConnectorTableSink.class.isAssignableFrom(PaimonTableSink.class));
        assertFalse(ConnectorTableSink.class.isAssignableFrom(OlapTableSink.class));
        assertFalse(ConnectorTableSink.class.isAssignableFrom(MysqlTableSink.class));
        assertFalse(ConnectorTableSink.class.isAssignableFrom(BlackHoleTableSink.class));
    }
}
