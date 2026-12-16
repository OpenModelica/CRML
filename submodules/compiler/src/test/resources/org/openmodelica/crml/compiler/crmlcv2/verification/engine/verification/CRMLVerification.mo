package CRMLVerification
  "Compares a signal of a simulation result with its counterpart in a reference"

  // A signal is a {time, value} matrix of at least one point, as
  // readSimulationResult(file, {time, x}) gives it. No function returns an empty
  // array: omc's script interpreter fails on one.
  //
  // The comparisons, each giving "MATCH" or "DIFFERS <how>":
  //
  // * steps: a discrete signal - an Integer, a Boolean4, a period's flag, an
  //   event's time, a count of ticks - is compared as the sequence of values it
  //   takes and the instants it takes them. Two results never sample at the same
  //   points, and an event instant may hold several values in one result (before
  //   and after) and one in the other, so the steps are normalised first: changes
  //   closer together than the time tolerance count as one, which keeps the last
  //   value, and a step back to the value already held disappears. That also
  //   removes zero-width pulses, which a result may or may not record depending
  //   on where its output points fall.
  //
  // * trajectory: a continuous (Real) signal is compared at each of the
  //   reference's time points, where the result's value, interpolated, must agree
  //   within a tolerance relative to the reference's range. Points within the
  //   time tolerance of a discontinuity in either signal are skipped.
  //
  // Compat converts a signal recorded in another representation before it is
  // compared; Log renders verdicts and signals as text.

  constant Real false4 = 3 "false4 as a number";
  constant Real true4 = 4 "true4 as a number";
  constant Real valueTolerance = 1e-3 "Relative tolerance of a trajectory's values";

  function steps "MATCH if two discrete signals take the same values at the same instants, otherwise DIFFERS and how"
    input Real actual[:, :] "{time, value} of the simulation result";
    input Real expected[:, :] "{time, value} of the reference";
    input Real tolerance "How far apart two instants may be and still count as the same";
    output String verdict;
  algorithm
    verdict := Log.verdict(stepsDifference(normalise(actual, tolerance), normalise(expected, tolerance), tolerance));
  end steps;

  function trajectory "MATCH if two continuous signals agree, otherwise DIFFERS and where"
    input Real actual[:, :] "{time, value} of the simulation result";
    input Real expected[:, :] "{time, value} of the reference";
    input Real tolerance "How far apart two instants may be and still count as the same";
    output String verdict;
  algorithm
    verdict := Log.verdict(trajectoryDifference(actual, expected, tolerance));
  end trajectory;

  function contains "True if name is one of names, as readSimulationResultVars gives them"
    input String names[:];
    input String name;
    output Boolean found = false;
  algorithm
    for candidate in names loop
      if candidate == name then
        found := true;
        return;
      end if;
    end for;
  end contains;

  package Compat "Converts a signal recorded in another representation into the one its comparison expects"

    function booleanToBoolean4 "A plain Boolean, 0 and 1, as false4 and true4"
      input Real signal[:, :];
      output Real converted[2, size(signal, 2)];
    algorithm
      converted := {signal[1, :], {if v > 0.5 then true4 else false4 for v in signal[2, :]}};
    end booleanToBoolean4;

    function pulsesToCount "A signal that is true4 for an instant at each tick, as the number of ticks so far"
      input Real signal[:, :];
      output Real count[:, :];
    protected
      Real buffer[2, size(signal, 2) + 1];
      Integer n = 1;
    algorithm
      buffer[:, 1] := {signal[1, 1], 0};
      for i in 1:size(signal, 2) loop
        if same(signal[2, i], true4) and (if i == 1 then true else not same(signal[2, i - 1], true4)) then
          n := n + 1;
          buffer[:, n] := {signal[1, i], n - 1};
        end if;
      end for;
      count := buffer[:, 1:n];
    end pulsesToCount;

  end Compat;

  package Log "Renders verdicts and signals as text"

    function verdict "MATCH for no difference, otherwise DIFFERS and the difference"
      input String difference;
      output String text;
    algorithm
      text := if difference == "" then "MATCH" else "DIFFERS " + difference;
    end verdict;

    function describe "The first steps, as [t=0: 3, t=2: 4, ...]"
      input Real steps[:, :];
      output String text = "[";
    algorithm
      for i in 1:min(size(steps, 2), 12) loop
        text := text + (if i == 1 then "" else ", ") + step(steps[:, i]);
      end for;
      text := text + (if size(steps, 2) > 12 then ", ...]" else "]");
    end describe;

    function step "A step as t=<time>: <value>"
      input Real s[2];
      output String text;
    algorithm
      text := "t=" + number(s[1]) + ": " + number(s[2]);
    end step;

    function number "A whole number without decimals, any other with up to 15 significant digits"
      input Real x;
      output String text;
    algorithm
      text := if x == floor(x) and abs(x) < 1e15 then String(integer(x)) else String(x, significantDigits = 15);
    end number;

  end Log;

protected

  function normalise "Steps closer together than tolerance count as one, keeping the last value; a step back to the value held disappears"
    input Real points[:, :];
    input Real tolerance;
    output Real normalised[:, :];
  protected
    Real c[:, :];
    Real buffer[2, size(points, 2)];
    Integer n = 0;
  algorithm
    c := changes(points);
    for i in 1:size(c, 2) loop
      if n > 0 then
        if c[1, i] - buffer[1, n] <= tolerance then
          n := n - 1;
        end if;
      end if;
      if n == 0 then
        n := 1;
        buffer[:, n] := c[:, i];
      elseif not same(buffer[2, n], c[2, i]) then
        n := n + 1;
        buffer[:, n] := c[:, i];
      end if;
    end for;
    normalised := buffer[:, 1:n];
  end normalise;

  function changes "The first point, and every point whose value differs from the one before"
    input Real points[:, :];
    output Real changed[:, :];
  protected
    Real buffer[2, size(points, 2)];
    Integer n = 0;
  algorithm
    for i in 1:size(points, 2) loop
      if i == 1 then
        n := 1;
        buffer[:, 1] := points[:, 1];
      elseif points[2, i] <> points[2, i - 1] then
        n := n + 1;
        buffer[:, n] := points[:, i];
      end if;
    end for;
    changed := buffer[:, 1:n];
  end changes;

  function stepsDifference "Empty if the steps agree within tolerance, otherwise what differs"
    input Real actual[:, :];
    input Real expected[:, :];
    input Real tolerance;
    output String difference = "";
  algorithm
    for i in 1:min(size(actual, 2), size(expected, 2)) loop
      if not same(actual[2, i], expected[2, i]) or abs(actual[1, i] - expected[1, i]) > tolerance then
        difference := "step " + String(i) + ": expected " + Log.step(expected[:, i]) + ", got "
          + Log.step(actual[:, i]) + "; expected " + Log.describe(expected) + ", got " + Log.describe(actual);
        return;
      end if;
    end for;
    if size(actual, 2) <> size(expected, 2) then
      difference := "expected " + String(size(expected, 2)) + " step(s) " + Log.describe(expected)
        + ", got " + String(size(actual, 2)) + " " + Log.describe(actual);
    end if;
  end stepsDifference;

  function trajectoryDifference
    "Empty if the result, interpolated at each of the reference's time points away from a discontinuity, agrees with it, otherwise where it does not"
    input Real actual[:, :];
    input Real expected[:, :];
    input Real tolerance "The time tolerance";
    output String difference = "";
  protected
    Real low;
    Real high;
    Real band;
    Real t;
    Real value;
    Real actualEvents[size(actual, 2)];
    Integer actualCount;
    Real expectedEvents[size(expected, 2)];
    Integer expectedCount;
    Integer j = 2 "The first point of actual at or after t, as t only grows";
  algorithm
    low := min(expected[2, :]);
    high := max(expected[2, :]);
    band := valueTolerance * max(1, max(high - low, max(abs(low), abs(high))));
    (actualEvents, actualCount) := discontinuities(actual, tolerance);
    (expectedEvents, expectedCount) := discontinuities(expected, tolerance);
    for i in 1:size(expected, 2) loop
      t := expected[1, i];
      if t <= actual[1, size(actual, 2)] + tolerance and not near(expectedEvents, expectedCount, t, 2 * tolerance)
          and not near(actualEvents, actualCount, t, 2 * tolerance) then
        // Linear between the points around t, constant beyond the ends.
        while j <= size(actual, 2) and actual[1, min(j, size(actual, 2))] < t loop
          j := j + 1;
        end while;
        if t <= actual[1, 1] then
          value := actual[2, 1];
        elseif j > size(actual, 2) then
          value := actual[2, size(actual, 2)];
        elseif actual[1, j] == actual[1, j - 1] then
          value := actual[2, j];
        else
          value := actual[2, j - 1] + (actual[2, j] - actual[2, j - 1]) * (t - actual[1, j - 1])
            / (actual[1, j] - actual[1, j - 1]);
        end if;
        if abs(value - expected[2, i]) > band then
          difference := "at t=" + Log.number(t) + ": expected " + Log.number(expected[2, i]) + ", got "
            + Log.number(value) + " (tolerance " + Log.number(band) + ")";
          return;
        end if;
      end if;
    end for;
  end trajectoryDifference;

  function discontinuities
    "The instants of the events of a signal, the first count of instants: two points closer together than tolerance with different values"
    input Real points[:, :];
    input Real tolerance;
    output Real instants[size(points, 2)] = fill(0.0, size(points, 2)) "Only the first count are instants; omc 1.28 rejects an output with unset elements";
    output Integer count = 0;
  algorithm
    for i in 2:size(points, 2) loop
      if points[1, i] - points[1, i - 1] <= tolerance and points[2, i - 1] <> points[2, i] then
        count := count + 1;
        instants[count] := points[1, i - 1];
      end if;
    end for;
  end discontinuities;

  function near "True if one of the first count of instants is within distance of t"
    input Real instants[:];
    input Integer count;
    input Real t;
    input Real distance;
    output Boolean isNear = false;
  algorithm
    for i in 1:count loop
      if abs(instants[i] - t) <= distance then
        isNear := true;
        return;
      end if;
    end for;
  end near;

  function same "True if a equals b, relative to b"
    input Real a;
    input Real b;
    output Boolean equal;
  algorithm
    equal := abs(a - b) <= 1e-9 * max(1, abs(b));
  end same;

end CRMLVerification;
