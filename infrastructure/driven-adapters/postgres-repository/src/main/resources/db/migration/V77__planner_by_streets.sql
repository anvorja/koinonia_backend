-- Ways are now measured along the streets, which in Cali are 1.36 times a straight line. The same people stay within
-- reach. What someone already adjusted is not touched.
UPDATE planner.settings SET reach = 4000, near_reach = 1400 WHERE version = 1;
