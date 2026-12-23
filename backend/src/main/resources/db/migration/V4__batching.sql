create function km(a float8,b float8,c float8,d float8) returns float8 language sql immutable as
$$ select 111.32*sqrt(power(c-a,2)+power((d-b)*cos(radians(a)),2)) $$;
