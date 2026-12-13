package com.steadygym.model

object MachineDefaults {
    /**
     * The machine an exercise screen starts on, or null for free weights. [sets] are all logged sets, oldest first.
     *
     * 1. In the workout that is running, whatever the last set of this exercise used, free weights included: that is
     *    a choice the person made today and it should survive leaving and re-opening the exercise.
     * 2. Otherwise the last machine this exercise was actually logged on, in any earlier workout. Sets logged on free
     *    weights are skipped here, so one forgotten switch does not become the default for every workout after it.
     * 3. Otherwise, if the exercise has exactly one machine, that one (it was added to be used).
     * 4. Otherwise free weights.
     *
     * Only machines that still exist are returned.
     */
    fun preselected(exerciseId: String, machines: List<Machine>, sets: List<LoggedSet>, activeSessionId: String?): String? {
        val known = machines.filter { it.exerciseId == exerciseId }.map { it.id }.toSet()
        val mine = sets.filter { it.exerciseId == exerciseId }
        if (activeSessionId != null) mine.lastOrNull { it.sessionId == activeSessionId }?.let { return it.machineId?.takeIf { id -> id in known } }
        mine.lastOrNull { it.machineId in known }?.let { return it.machineId }
        return known.singleOrNull()
    }
}
