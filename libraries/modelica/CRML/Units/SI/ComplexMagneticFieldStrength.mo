within CRML.Units.SI;

operator record ComplexMagneticFieldStrength = Complex(redeclare CRML.Units.SI.MagneticFieldStrength re, redeclare CRML.Units.SI.MagneticFieldStrength im) "Complex magnetic field strength" annotation(Documentation(info = "
## Copyright © EDF 2026 - CurrentYear   
## CRML Modelica Library Version 1.0   
    "), version = "1.0");