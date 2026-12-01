within CRML.Units.SI;

operator record ComplexMagneticPotentialDifference = Complex(redeclare CRML.Units.SI.MagneticPotentialDifference re, redeclare CRML.Units.SI.MagneticPotentialDifference im) "Complex magnetic potential difference" annotation(Documentation(info = "
## Copyright © EDF 2026 - CurrentYear   
## CRML Modelica Library Version 1.0   
    "), version = "1.0");