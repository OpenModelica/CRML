within CRML.ETL.Utilities;

function getRandom
        input Integer s;
        output Real x;
      algorithm
        x := Modelica.Math.Random.Utilities.impureRandom(id = s);
      annotation(
    Documentation(info = "
## Copyright © EDF 2026 - CurrentYear   
## CRML Modelica Library Version 1.0   
    "),
    version = "1.0");
end getRandom;