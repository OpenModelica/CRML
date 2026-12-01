within CRML.Units.SI;

operator record ComplexMagneticFlux = Complex(redeclare CRML.Units.SI.MagneticFlux re, redeclare CRML.Units.SI.MagneticFlux im) "Complex magnetic flux" annotation(Documentation(info = "
## Copyright © EDF 2026 - CurrentYear   
## CRML Modelica Library Version 1.0   
    "), version = "1.0");