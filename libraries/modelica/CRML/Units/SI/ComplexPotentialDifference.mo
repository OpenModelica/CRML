within CRML.Units.SI;

operator record ComplexPotentialDifference = Complex(redeclare CRML.Units.SI.PotentialDifference re, redeclare CRML.Units.SI.PotentialDifference im) "Complex electric potential difference" annotation(Documentation(info = "
## Copyright © EDF 2026 - CurrentYear   
## CRML Modelica Library Version 1.0   
    "), version = "1.0");