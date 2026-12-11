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

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

/**
 * How INSERT planning and execution treat a table. A table declares its traits through
 * {@link Table#getWriteTraits()}; the planner and executor check a trait instead of listing table types, so a
 * new table format opts in by declaring traits and does not have to edit every site.
 */
public enum TableWriteTrait {
    /** The table is written by a BE file sink: connector sink spill applies, geo types are refused. */
    CONNECTOR_FILE_SINK,
    /** The sink can run on the pipeline engine. */
    PIPELINE_SINK,
    /** The sink fragment gets an explicit sink DOP and counts as having a table sink. */
    TABLE_SINK_FRAGMENT,
    /** Static partition INSERT where the partition columns are identity columns skipped from the select list. */
    HIVE_STYLE_STATIC_PARTITION,
    /** An external lake table written by a connector sink, validated by the external write checks. */
    EXTERNAL_WRITE_TARGET,
    /** INSERT OVERWRITE is handled by the connector sink and not by an overwrite job. */
    CONNECTOR_SINK_OVERWRITE,
    /** The table cannot be written when it is resolved in the internal catalog. */
    INTERNAL_CATALOG_UNSUPPORTED,
    /** INSERT does not open a StarRocks load transaction. */
    NO_LOAD_TRANSACTION;

    private static final Set<TableWriteTrait> LAKE_TABLE = Collections.unmodifiableSet(EnumSet.of(
            CONNECTOR_FILE_SINK, PIPELINE_SINK, TABLE_SINK_FRAGMENT, HIVE_STYLE_STATIC_PARTITION,
            EXTERNAL_WRITE_TARGET, CONNECTOR_SINK_OVERWRITE, INTERNAL_CATALOG_UNSUPPORTED, NO_LOAD_TRANSACTION));
    private static final Set<TableWriteTrait> PAIMON = Collections.unmodifiableSet(EnumSet.of(
            PIPELINE_SINK, TABLE_SINK_FRAGMENT, EXTERNAL_WRITE_TARGET, CONNECTOR_SINK_OVERWRITE,
            NO_LOAD_TRANSACTION));
    // Milestone 1 appends only: no HIVE_STYLE_STATIC_PARTITION (static partition INSERT is refused) and no
    // CONNECTOR_SINK_OVERWRITE (INSERT OVERWRITE is refused). The commit is a Delta log entry, not a load transaction.
    private static final Set<TableWriteTrait> DELTA_LAKE = Collections.unmodifiableSet(EnumSet.of(
            CONNECTOR_FILE_SINK, PIPELINE_SINK, TABLE_SINK_FRAGMENT, EXTERNAL_WRITE_TARGET, NO_LOAD_TRANSACTION));
    private static final Set<TableWriteTrait> TABLE_FUNCTION = Collections.unmodifiableSet(EnumSet.of(
            CONNECTOR_FILE_SINK, PIPELINE_SINK, TABLE_SINK_FRAGMENT, NO_LOAD_TRANSACTION));
    private static final Set<TableWriteTrait> BLACK_HOLE = Collections.unmodifiableSet(EnumSet.of(
            PIPELINE_SINK, NO_LOAD_TRANSACTION));
    private static final Set<TableWriteTrait> MYSQL = Collections.unmodifiableSet(EnumSet.of(PIPELINE_SINK));
    private static final Set<TableWriteTrait> SYSTEM = Collections.unmodifiableSet(EnumSet.of(NO_LOAD_TRANSACTION));

    /**
     * The traits of the tables of a type. Olap-like types are not listed: {@link OlapTable} declares its own.
     */
    static Set<TableWriteTrait> forType(Table.TableType type) {
        if (type == null) {
            return Collections.emptySet();
        }
        switch (type) {
            case HIVE:
            case ICEBERG:
                return LAKE_TABLE;
            case PAIMON:
                return PAIMON;
            case DELTALAKE:
                return DELTA_LAKE;
            case TABLE_FUNCTION:
                return TABLE_FUNCTION;
            case BLACKHOLE:
                return BLACK_HOLE;
            case MYSQL:
                return MYSQL;
            case SCHEMA:
                return SYSTEM;
            default:
                return Collections.emptySet();
        }
    }
}
