/*
 *  Licensed to GraphHopper GmbH under one or more contributor
 *  license agreements. See the NOTICE file distributed with this work for
 *  additional information regarding copyright ownership.
 *
 *  GraphHopper GmbH licenses this file to you under the Apache License,
 *  Version 2.0 (the "License"); you may not use this file except in
 *  compliance with the License. You may obtain a copy of the License at
 *
 *       http://www.apache.org/licenses/LICENSE-2.0
 *
 *  Unless required by applicable law or agreed to in writing, software
 *  distributed under the License is distributed on an "AS IS" BASIS,
 *  WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *  See the License for the specific language governing permissions and
 *  limitations under the License.
 */
package com.graphhopper.routing.util;

import com.graphhopper.routing.ev.*;
import com.graphhopper.routing.util.parsers.BikeAccessParser;
import com.graphhopper.routing.util.parsers.CarAccessParser;
import com.graphhopper.routing.util.parsers.FootAccessParser;
import com.graphhopper.storage.RAMDirectory;
import com.graphhopper.storage.StorableProperties;
import com.graphhopper.util.PMap;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * @author Peter Karich
 */
public class EncodingManagerTest {

    @Test
    public void testSupportFords() {
        EncodingManager manager = new EncodingManager.Builder()
                .add(VehicleAccess.create("car"))
                .add(VehicleAccess.create("bike"))
                .add(VehicleAccess.create("foot"))
                .add(Roundabout.create())
                .build();

        // 1) default -> no block fords
        assertFalse(new CarAccessParser(manager, new PMap()).isBlockFords());
        assertFalse(new BikeAccessParser(manager, new PMap()).isBlockFords());
        assertFalse(new FootAccessParser(manager, new PMap()).isBlockFords());

        // 2) true
        assertTrue(new CarAccessParser(manager, new PMap("block_fords=true")).isBlockFords());
        assertTrue(new BikeAccessParser(manager, new PMap("block_fords=true")).isBlockFords());
        assertTrue(new FootAccessParser(manager, new PMap("block_fords=true")).isBlockFords());

        // 3) false
        assertFalse(new CarAccessParser(manager, new PMap("block_fords=false")).isBlockFords());
        assertFalse(new BikeAccessParser(manager, new PMap("block_fords=false")).isBlockFords());
        assertFalse(new FootAccessParser(manager, new PMap("block_fords=false")).isBlockFords());
    }

    @Test
    public void testRegisterOnlyOnceAllowed() {
        DecimalEncodedValueImpl speedEnc = new DecimalEncodedValueImpl("speed", 5, 5, false);
        EncodingManager.start().add(speedEnc).build();
        assertThrows(IllegalStateException.class, () -> EncodingManager.start().add(speedEnc).build());
    }

    @Test
    public void testGetVehicles() {
        EncodingManager em = EncodingManager.start()
                .add(VehicleAccess.create("car"))
                .add(VehicleAccess.create("bike")).add(VehicleSpeed.create("bike", 4, 2, true))
                .add(VehicleSpeed.create("roads", 5, 5, false))
                .add(VehicleAccess.create("hike")).add(new DecimalEncodedValueImpl("whatever_hike_average_speed_2022", 5, 5, true))
                .add(RoadAccess.create())
                .build();
        // only for bike+hike there is access+'speed'
        assertEquals(Arrays.asList("bike", "hike"), em.getVehicles());
    }

    @Test
    public void graphKeepsItsEnumValuesIfTheEnumChanged() {
        // as in graphs that were imported before CYCLE_SMOOTHNESS_GOOD was inserted before BICYCLE_YES
        List<String> orderAtImport = Stream.of(RoadEnvironment.values()).filter(e -> e != RoadEnvironment.CYCLE_SMOOTHNESS_GOOD).map(Enum::name).toList();
        EdgeIntAccess edgeIntAccess = new ArrayEdgeIntAccess(1);
        StorableProperties properties = storeRoadEnvironment(orderAtImport, RoadEnvironment.BICYCLE_NO, edgeIntAccess);
        assertTrue(properties.get("graph.em.enum_order").contains("\"CYCLE_SHARE_BUSWAY\",\"BICYCLE_YES\""));

        EnumEncodedValue<RoadEnvironment> loaded = EncodingManager.fromProperties(properties)
                .getEnumEncodedValue(RoadEnvironment.KEY, RoadEnvironment.class);
        assertEquals(RoadEnvironment.BICYCLE_NO, loaded.getEnum(false, 0, edgeIntAccess));
        assertEquals(RoadEnvironment.values().length, Set.of(loaded.getValues()).size());

        // this is what happened without the stored order
        properties.remove("graph.em.enum_order");
        loaded = EncodingManager.fromProperties(properties).getEnumEncodedValue(RoadEnvironment.KEY, RoadEnvironment.class);
        assertEquals(RoadEnvironment.BICYCLE_YES, loaded.getEnum(false, 0, edgeIntAccess));
    }

    @Test
    public void graphWithUnknownEnumValueIsRejected() {
        StorableProperties properties = storeRoadEnvironment(Stream.of(RoadEnvironment.values()).map(Enum::name).toList(),
                RoadEnvironment.ROAD, new ArrayEdgeIntAccess(1));
        properties.put("graph.em.enum_order", "{\"road_environment\":[\"OTHER\",\"FROM_THE_FUTURE\"]}");
        IllegalStateException ex = assertThrows(IllegalStateException.class, () -> EncodingManager.fromProperties(properties));
        assertTrue(ex.getMessage().contains("road_environment"), ex.getMessage());
    }

    private StorableProperties storeRoadEnvironment(List<String> order, RoadEnvironment value, EdgeIntAccess edgeIntAccess) {
        EnumEncodedValue<RoadEnvironment> enc = RoadEnvironment.create();
        EncodingManager em = EncodingManager.start().add(enc).build();
        enc.setStoredOrder(order);
        enc.setEnum(false, 0, edgeIntAccess, value);
        StorableProperties properties = new StorableProperties(new RAMDirectory());
        EncodingManager.putEncodingManagerIntoProperties(em, properties);
        return properties;
    }

}
