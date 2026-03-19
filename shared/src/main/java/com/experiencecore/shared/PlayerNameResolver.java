package com.experiencecore.shared;

import java.util.Map;
import java.util.UUID;

@FunctionalInterface
public interface PlayerNameResolver {

    Map<UUID, String> resolve(Iterable<UUID> playerIds);
}
