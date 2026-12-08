package com.arianesline.plugincontainer;

import java.io.File;
import java.util.List;
import java.util.Optional;

import com.arianesline.cavelib.api.AggregationClosure;
import com.arianesline.cavelib.api.AggregationInterface;
import com.arianesline.cavelib.api.AggregationMemberInterface;
import com.arianesline.cavelib.api.StationSource;

/** Empty aggregation exposed by the development host for a simulated .agr load. */
final class AggregationImpl implements AggregationInterface {
    private final File file;

    AggregationImpl(File file) {
        this.file = file;
    }

    @Override
    public String getName() {
        String name = file.getName();
        return name.substring(0, name.lastIndexOf('.'));
    }

    @Override
    public File getFile() {
        return file;
    }

    @Override
    public File getRootFolder() {
        return file.getAbsoluteFile().getParentFile();
    }

    @Override
    public List<AggregationMemberInterface> getMembers() {
        return List.of();
    }

    @Override
    public List<AggregationClosure> getClosures() {
        return List.of();
    }

    @Override
    public Optional<StationSource> getStationSource(int stationId) {
        return Optional.empty();
    }
}
