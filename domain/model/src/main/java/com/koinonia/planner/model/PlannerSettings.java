package com.koinonia.planner.model;

import com.koinonia.shared.Headcount;

/**
 * What the super administrator may adjust. Who plans only chooses a goal.
 *
 * @param reach     farthest that someone would go, in meters
 * @param nearReach the same for who needs somewhere near
 * @param least     fewer than this do not make a new group; who leads and who hosts are not counted
 * @param rest      how much a home that already hosts a group is left to rest, from 0 to 3
 */
public record PlannerSettings(int reach, int nearReach, int least, int ideal, int most, int rest, int version) {
    private static final int SHORTEST = 300;
    private static final int LONGEST = 15_000;
    private static final int CROWD = 48;
    private static final int REST_MOST = 3;

    public PlannerSettings adjust(PlannerSettings given) {
        if (given.version != version) {
            throw PlannerException.changed();
        }
        if (given.nearReach < SHORTEST || given.nearReach > given.reach || given.reach > LONGEST) {
            throw PlannerException.invalid("Distancias: entre " + SHORTEST + " y " + LONGEST
                    + " metros, y la de quien necesita un lugar cerca no puede ser la mayor.");
        }
        // With fewer, a number would tell who they are.
        if (given.least < Headcount.SHOWN_FROM || given.ideal < given.least || given.most < given.ideal
                || given.most > CROWD) {
            throw PlannerException.invalid("Tamaño del grupo: el mínimo va desde " + Headcount.SHOWN_FROM
                    + ", y no puede pasar del ideal ni el ideal del máximo, que llega hasta " + CROWD + ".");
        }
        if (given.rest < 0 || given.rest > REST_MOST) {
            throw PlannerException.invalid("Descanso de quien ya recibe un grupo: entre 0 y " + REST_MOST + ".");
        }
        return new PlannerSettings(given.reach, given.nearReach, given.least, given.ideal, given.most, given.rest,
                version + 1);
    }
}
