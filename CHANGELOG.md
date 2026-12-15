# Changelog

What each version of `ltr8-http` changed. The versions are the project's, the same in every port.

## Unreleased

The first release. It reads the media type of RFC 6838, with the parameters of RFC 9110 and the
structured syntax suffix of RFC 6839. A text's length and a name's are counted in code points. It
depends on ltr8-unicode-units 1.0.0, by which it counts them, names a refused character and quotes a
refused text in a message.
