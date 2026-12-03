package com.equbik;

import com.equbik.dsat.Dsat;
import com.equbik.dsat.DsatException;
import com.equbik.dsat.RunResult;
import com.equbik.framework.services.JSONParser;

import java.util.Arrays;

/**
 * Emil Vasilyev
 * emilvasily@gmail.com
 * https://www.linkedin.com/in/emilvas/
 **/

public class Launcher {

    /*
     * Launcher class to start the app using CMD. Just provide the path to your environment and scenarios.
     * It is a thin main: the arguments go to Dsat.builder(), and the result decides the exit code
     */

    static final String USAGE = "Usage: java -jar dsat.jar <environment.json> <scenario> [<scenario> ...]"
            + System.lineSeparator()
            + "  <scenario> is a file or a directory; name the format explicitly with a prefix, e.g. json:scenario.txt";

    public static void main(String[] args) {
        System.setProperty("file.encoding", "UTF-8");

        if (args.length < 2) {
            System.err.println(USAGE);
            System.exit(2);
        }
        String[] scenarios = Arrays.copyOfRange(args, 1, args.length);

        RunResult result;
        try {
            result = Dsat.builder().env(args[0]).scenarios(scenarios).build().run();
        } catch (DsatException e) {
            System.err.println(e.getMessage());
            System.exit(2);
            return;
        }
        JSONParser.convertSuite(result.suite());
        System.exit(result.exitCode());
    }

}
