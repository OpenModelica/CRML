within CRML.Units.SI;

operator record ComplexMagneticPotential = Complex(redeclare CRML.Units.SI.MagneticPotential re, redeclare CRML.Units.SI.MagneticPotential im) "Complex magnetic potential" annotation(Documentation(info = "
## Copyright © EDF 2026 - CurrentYear   
## CRML Modelica Library Version 1.0   
    "), version = "1.0");